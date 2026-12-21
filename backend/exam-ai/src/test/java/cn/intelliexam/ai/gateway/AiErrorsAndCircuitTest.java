package cn.intelliexam.ai.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AiErrorsAndCircuitTest {

    @Test
    void mapsUnavailableCodesToSafeHttpStatuses() {
        AiErrors errors = new AiErrors();

        var rate = errors.handle(new ModelGateway.Unavailable("AI_RATE_LIMIT"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rate.getStatusCode());
        assertEquals("AI_RATE_LIMIT", rate.getBody().code());

        var budget = errors.handle(new ModelGateway.Unavailable("AI_BUDGET"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, budget.getStatusCode());

        var bad = errors.handle(new ModelGateway.Unavailable("AI_INVALID_REQUEST"));
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());

        var down = errors.handle(new ModelGateway.Unavailable("AI_NOT_CONFIGURED"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, down.getStatusCode());
        assertFalse(down.getBody().message().contains("sk-"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, errors.handle(new ModelGateway.Unavailable("AI_CIRCUIT_OPEN")).getStatusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, errors.handle(new ModelGateway.Unavailable("AI_TIMEOUT")).getStatusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, errors.handle(new ModelGateway.Unavailable("AI_BUSY")).getStatusCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, errors.handle(new ModelGateway.Unavailable(null)).getStatusCode());
    }

    @Test
    void circuitOpensHalfOpensAndRecoversCleanly() {
        Circuit circuit = new Circuit();
        long t0 = 1_000_000_000L;
        assertEquals("CLOSED", circuit.state(t0));
        assertTrue(circuit.acquire(t0));

        circuit.complete(t0, true);
        circuit.complete(t0, true);
        assertEquals("CLOSED", circuit.state(t0));

        circuit.complete(t0, true);
        assertEquals("OPEN", circuit.state(t0 + 1));
        assertFalse(circuit.acquire(t0 + 1));

        long afterCooldown = t0 + TimeUnit.SECONDS.toNanos(31);
        assertEquals("HALF_OPEN", circuit.state(afterCooldown));
        assertTrue(circuit.acquire(afterCooldown));
        assertFalse(circuit.acquire(afterCooldown), "半开期间仅允许单探测请求");

        circuit.release();
        assertTrue(circuit.acquire(afterCooldown));
        circuit.complete(afterCooldown, false);
        assertEquals("CLOSED", circuit.state(afterCooldown));
    }
}
