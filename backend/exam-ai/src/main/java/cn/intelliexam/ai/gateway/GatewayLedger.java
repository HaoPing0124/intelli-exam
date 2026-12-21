package cn.intelliexam.ai.gateway;

import cn.intelliexam.common.Db;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static cn.intelliexam.ai.gateway.GatewayProperties.*;
import static cn.intelliexam.ai.gateway.ModelGateway.*;

@Service
class GatewayLedger {
    record Scope(String key, BigDecimal budget, int rpm) {}
    record Ticket(long id, LocalDate day, List<Scope> scopes, BigDecimal reserved) {}
    record Tokens(int input, int output) {}

    private final Db db;
    private final GatewayProperties config;

    GatewayLedger(Db db, GatewayProperties config) {
        this.db = db;
        this.config = config;
    }

    @Transactional
    public Ticket reserve(Request request, String trace, Provider p, Capability mode) {
        var scopes = new ArrayList<Scope>();
        scopes.add(new Scope("system", config.dailyBudget(), config.rpm()));
        if (request.courseId() != null) {
            scopes.add(new Scope("course/" + request.courseId(), config.courseDailyBudget(), config.courseRpm()));
        }
        scopes.add(new Scope("user/" + request.actorId(), config.userDailyBudget(), config.userRpm()));
        scopes.add(new Scope("provider/" + p.id(), p.dailyBudget(), config.rpm()));

        // 按 UTF-8 字节上界、消息封装余量及最大输出预留，供应商实际用量优先。
        int bytes = request.input().getBytes(StandardCharsets.UTF_8).length;
        boolean vector = mode == Capability.EMBED;
        if (!vector) bytes += request.system().getBytes(StandardCharsets.UTF_8).length;
        BigDecimal reserved = p.cost(bytes + 256, vector ? 0 : p.maxTokens());
        var now = db.now();
        var day = LocalDate.ofInstant(now, ZoneOffset.UTC);
        long minute = now.getEpochSecond() / 60;
        for (Scope s : scopes) {
            db.update("""
                    insert into ai_quota(charge_day,scope_key) values(?,?)
                    on duplicate key update allocated=allocated
                    """, day, s.key);
            var row = db.one("""
                    select allocated, minute_slot, requests from ai_quota
                    where charge_day=? and scope_key=? for update
                    """, day, s.key);
            int requests = row.id("minuteSlot") == minute ? row.num("requests") : 0;
            if (requests >= s.rpm) throw new Unavailable("AI_RATE_LIMIT");
            if (row.decimal("allocated").add(reserved).compareTo(s.budget) > 0) {
                throw new Unavailable("AI_BUDGET");
            }
            db.update("""
                    update ai_quota set allocated=allocated+?, minute_slot=?, requests=?
                    where charge_day=? and scope_key=?
                    """, reserved, minute, requests + 1, day, s.key);
        }
        if (db.count("""
                select count(*) from ai_call_log
                where provider=? and finished_at is null and lease_until>?
                """, p.id(), now) >= p.concurrency()) throw new Unavailable("AI_BUSY");
        long id = db.insert("""
                insert into ai_call_log(trace_id,actor_id,course_id,task,template_version,data_type,capability,
                  input_digest,provider,model,config_digest,price_version,reserved,created_at,lease_until)
                values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, trace, request.actorId(), request.courseId(), request.task(), request.template(),
                request.data().name(), mode.name(), digest(request.system() + "\n" + request.input()),
                p.id(), p.model(), p.fingerprint(), p.priceVersion(), reserved, now,
                now.plusMillis(p.timeoutMs() + 5000L));
        return new Ticket(id, day, scopes, reserved);
    }

    @Transactional
    public void finish(Ticket t, Provider p, Tokens tokens, long elapsed, String failure) {
        BigDecimal cost = tokens == null ? null : p.cost(tokens.input, tokens.output);
        if (db.update("""
                update ai_call_log set cost=?, input_tokens=?, output_tokens=?, elapsed_ms=?,
                  failure=?, finished_at=utc_timestamp(3) where id=? and finished_at is null
                """, cost, tokens == null ? null : tokens.input, tokens == null ? null : tokens.output,
                elapsed, failure, t.id) == 0 || cost == null) return;
        for (Scope s : t.scopes) {
            if (db.update("""
                    update ai_quota set allocated=allocated+? where charge_day=? and scope_key=?
                    """, cost.subtract(t.reserved), t.day, s.key) != 1) {
                throw new Unavailable("AI_ACCOUNTING");
            }
        }
    }
}
