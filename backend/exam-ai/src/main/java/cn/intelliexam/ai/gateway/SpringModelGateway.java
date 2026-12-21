package cn.intelliexam.ai.gateway;

import cn.intelliexam.common.TraceFilter;
import com.openai.errors.OpenAIServiceException;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static cn.intelliexam.ai.gateway.GatewayProperties.*;
import static cn.intelliexam.ai.gateway.GatewayProperties.Capability.*;

@Service
@EnableConfigurationProperties(GatewayProperties.class)
class SpringModelGateway implements ModelGateway {
    private record Target(Provider provider, Capability mode) {}
    private record Result(SpringAiClient.Output output, Provider provider, String trace) {}
    private record Failure(String code, boolean retry, boolean outage) {}

    private final GatewayLedger ledger;
    private final MeterRegistry metrics;
    private final List<Provider> providers;
    private final Map<Target, SpringAiClient> clients = new ConcurrentHashMap<>();
    private final Map<String, Circuit> circuits = new ConcurrentHashMap<>();
    private final ExecutorService workers = new ThreadPoolExecutor(4, 32, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), Thread.ofPlatform().daemon().name("ai-http-", 0).factory());

    SpringModelGateway(GatewayProperties config, GatewayLedger ledger, MeterRegistry metrics) {
        this.ledger = ledger;
        this.metrics = metrics;
        providers = config.providers().stream().filter(Provider::configured)
                .filter(p -> config.providers().stream().filter(q -> p.id().equals(q.id())).count() == 1).toList();
        providers.forEach(p -> circuits.put(p.id(), new Circuit()));
    }

    @PreDestroy void shutdown() { workers.shutdownNow(); }

    String state(Provider p) {
        var circuit = circuits.get(p.id());
        return circuit == null ? "UNCONFIGURED" : circuit.state(System.nanoTime());
    }

    private List<Provider> candidates(Data data, Capability mode) {
        return providers.stream().filter(p -> p.capabilities().contains(mode) && p.allowed().contains(data)).toList();
    }

    @Override public Route route(Data data) {
        var options = data == null ? List.<Provider>of() : candidates(data, STRUCTURED);
        if (options.isEmpty()) return new Route(false, "", "");
        return new Route(true, options.getFirst().model(), digest(options.stream().map(Provider::fingerprint).toList().toString()));
    }

    @Override public Route embedRoute(Data data) {
        var options = data == null ? List.<Provider>of() : candidates(data, EMBED);
        if (options.isEmpty()) return new Route(false, "", "");
        var p = options.getFirst();
        String space = digest(p.id() + "\n" + p.baseUrl() + "\n" + p.model()).substring(0, 16);
        return new Route(true, p.model() + "@" + space, p.fingerprint());
    }

    @Override public List<ProviderStatus> providerStatuses() {
        return providers.stream().map(p -> new ProviderStatus(
                p.id(), p.model(),
                p.capabilities().stream().map(Enum::name).collect(Collectors.toCollection(TreeSet::new)),
                p.allowed().stream().map(Enum::name).collect(Collectors.toCollection(TreeSet::new)),
                Objects.toString(p.policy(), ""), p.priceVersion(), p.dailyBudget(),
                p.timeoutMs(), p.concurrency(), p.maxTokens(), state(p)
        )).toList();
    }

    @Override public Reply structured(Request r) { return text(r, STRUCTURED, null); }

    @Override public Reply chat(Request r, Consumer<String> draft) { return text(r, CHAT, draft); }

    private Reply text(Request r, Capability mode, Consumer<String> draft) {
        var result = execute(r, mode, draft);
        return new Reply(result.output.content.toString(), result.provider.model(), result.trace);
    }

    @Override public Vector embed(Request r) {
        var result = execute(r, EMBED, null);
        var p = result.provider;
        String space = digest(p.id() + "\n" + p.baseUrl() + "\n" + p.model()).substring(0, 16);
        return new Vector(result.output.vector, p.model() + "@" + space, result.trace);
    }

    private Result execute(Request r, Capability mode, Consumer<String> draft) {
        if (r == null || r.data() == null || r.actorId() <= 0 || r.courseId() != null && r.courseId() <= 0
                || !label(r.task(), 64) || !label(r.template(), 64) || r.input() == null || r.input().isBlank()
                || r.input().length() > 131072 || mode != EMBED && (r.system() == null || r.system().isBlank())
                || r.system() != null && r.system().length() > 32768) throw new Unavailable("AI_INVALID_REQUEST");
        var options = candidates(r.data(), mode);
        if (options.isEmpty()) throw new Unavailable("AI_NOT_CONFIGURED");
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw new Unavailable("AI_TRANSACTION");
        var primary = options.getFirst();
        var alternative = mode == EMBED ? primary : options.stream().skip(1)
                .filter(primary::alternative).findFirst().orElse(primary);
        String trace = TraceFilter.id();
        for (int attempt = 0; attempt < 2; attempt++) {
            Provider p = attempt == 0 ? primary : alternative;
            Circuit circuit = circuits.get(p.id());
            if (!circuit.acquire(System.nanoTime())) {
                if (attempt == 0 && alternative != primary) continue;
                throw new Unavailable("AI_CIRCUIT_OPEN");
            }
            GatewayLedger.Ticket ticket;
            try {
                ticket = ledger.reserve(r, trace, p, mode);
            } catch (RuntimeException ex) {
                circuit.release();
                if (ex instanceof Unavailable unavailable) throw unavailable;
                throw new Unavailable("AI_ACCOUNTING");
            }
            var output = new SpringAiClient.Output();
            long start = System.nanoTime();
            Failure failure = invoke(new Target(p, mode), r, draft, output);
            long elapsed = System.nanoTime() - start;
            String code = failure == null ? null : failure.code;
            circuit.complete(System.nanoTime(), failure != null && failure.outage);
            metrics.timer("ie.ai.call", "provider", p.id(), "mode", mode.name(), "result",
                    code == null ? "OK" : code).record(elapsed, TimeUnit.NANOSECONDS);
            if (output.tokens == null) metrics.counter("ie.ai.pending", "provider", p.id()).increment();
            else {
                metrics.counter("ie.ai.cost", "provider", p.id()).increment(
                        p.cost(output.tokens.input(), output.tokens.output()).doubleValue());
                metrics.counter("ie.ai.tokens", "provider", p.id()).increment(
                        (long) output.tokens.input() + output.tokens.output());
            }
            try {
                ledger.finish(ticket, p, output.tokens, TimeUnit.NANOSECONDS.toMillis(elapsed), code);
            } catch (RuntimeException e) {
                // 预留记录已提交。核销失败时拒绝重放，交由对账。
                throw new Unavailable("AI_ACCOUNTING");
            }
            if (failure == null) return new Result(output, p, trace);
            if (attempt > 0 || !failure.retry || output.received) throw new Unavailable(code);
            try {
                Thread.sleep(ThreadLocalRandom.current().nextLong(100, 201));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new Unavailable("AI_CANCELLED");
            }
        }
        throw new Unavailable("AI_UNAVAILABLE");
    }

    private Failure invoke(Target target, Request r, Consumer<String> draft, SpringAiClient.Output output) {
        Future<?> future;
        try {
            future = workers.submit(() -> {
                var client = clients.computeIfAbsent(target, t -> new SpringAiClient(t.provider, t.mode));
                if (Thread.currentThread().isInterrupted()) throw new Unavailable("AI_CANCELLED");
                client.call(r, target.mode, draft, output);
            });
        } catch (RejectedExecutionException e) {
            output.tokens = new GatewayLedger.Tokens(0, 0); // 队列已满，明确未发送。
            return new Failure("AI_BUSY", false, false);
        }
        try {
            future.get(target.provider.timeoutMs(), TimeUnit.MILLISECONDS);
            return null;
        } catch (TimeoutException e) {
            future.cancel(true);
            return new Failure("AI_TIMEOUT", false, true);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            return new Failure("AI_CANCELLED", false, false);
        } catch (ExecutionException e) {
            return classify(e);
        }
    }

    private static Failure classify(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof Unavailable e) return new Failure(e.getMessage(), false, false);
            if (cause instanceof OpenAIServiceException e) {
                return switch (e.statusCode()) {
                    case 401, 403 -> new Failure("AI_AUTH", false, false);
                    case 402 -> new Failure("AI_BUDGET", false, false);
                    case 429 -> new Failure("AI_RATE_LIMIT", false, false);
                    case 503 -> new Failure("AI_UNAVAILABLE", true, true);
                    default -> new Failure("AI_PROVIDER", false, e.statusCode() >= 500);
                };
            }
            if (cause instanceof ConnectException || cause instanceof UnknownHostException) {
                return new Failure("AI_CONNECT", true, true);
            }
            if (cause instanceof InterruptedIOException || cause instanceof TimeoutException) {
                return new Failure("AI_TIMEOUT", false, true);
            }
        }
        return new Failure("AI_PROVIDER", false, true);
    }
}
