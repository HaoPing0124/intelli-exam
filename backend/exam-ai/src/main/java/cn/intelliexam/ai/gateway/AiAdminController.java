package cn.intelliexam.ai.gateway;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Db;
import cn.intelliexam.common.Page;
import cn.intelliexam.common.Row;
import cn.intelliexam.security.Actor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;

/** 管理员模型状态、用量与费用监控接口（R20）。不返回密钥、提示词原文或答卷正文。 */
@RestController
@RequestMapping("/api/v1/ai/admin")
public class AiAdminController {
    private final ModelGateway gateway;
    private final GatewayProperties config;
    private final Db db;

    public AiAdminController(ModelGateway gateway, GatewayProperties config, Db db) {
        this.gateway = gateway;
        this.config = config;
        this.db = db;
    }

    @GetMapping("/overview")
    public Api<Row> overview(@RequestParam(defaultValue = "7") int days) {
        Actor.require("ai.manage");
        int window = Math.max(1, Math.min(days, 90));
        var now = db.now();
        var since = now.minusSeconds((long) window * 86400L);
        var today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        var providers = gateway.providerStatuses();

        var summary = db.one("""
                select count(*) total_calls,
                       coalesce(sum(case when failure is null and finished_at is not null then 1 else 0 end), 0) success_calls,
                       coalesce(sum(case when failure is not null then 1 else 0 end), 0) failed_calls,
                       coalesce(sum(case when cost is null and finished_at is not null then 1 else 0 end), 0) pending_cost_calls,
                       coalesce(sum(input_tokens), 0) input_tokens,
                       coalesce(sum(output_tokens), 0) output_tokens,
                       coalesce(sum(cost), 0) confirmed_cost,
                       coalesce(sum(case when cost is null then reserved else 0 end), 0) pending_reserved,
                       coalesce(avg(elapsed_ms), 0) avg_elapsed_ms
                from ai_call_log where created_at >= ?
                """, since);

        var byProvider = db.list("""
                select provider, model, count(*) total_calls,
                       coalesce(sum(case when failure is null and finished_at is not null then 1 else 0 end), 0) success_calls,
                       coalesce(sum(case when cost is null and finished_at is not null then 1 else 0 end), 0) pending_cost_calls,
                       coalesce(sum(input_tokens), 0) input_tokens,
                       coalesce(sum(output_tokens), 0) output_tokens,
                       coalesce(sum(cost), 0) confirmed_cost,
                       coalesce(avg(elapsed_ms), 0) avg_elapsed_ms
                from ai_call_log where created_at >= ?
                group by provider, model order by total_calls desc
                """, since);

        // 与配额账本使用同一 UTC 日期。没有调用的日期保留为零，不推断供应商健康度。
        var firstDay = today.minusDays(6);
        var byDate = new HashMap<String, Row>();
        for (var row : db.list("""
                select cast(date(created_at) as char) usage_date, count(*) total_calls,
                       count(failure) failed_calls,
                       sum(case when finished_at is not null and failure is null then 1 else 0 end) success_calls
                from ai_call_log where created_at >= ? and created_at <= ?
                group by usage_date
                """, firstDay.atStartOfDay(ZoneOffset.UTC).toInstant(), now))
            byDate.put(row.str("usageDate"), row);
        var week = new ArrayList<Row>(7);
        for (int i = 0; i < 7; i++) {
            var date = firstDay.plusDays(i).toString();
            week.add(byDate.getOrDefault(date, new Row().with("usageDate", date)
                    .with("totalCalls", 0).with("failedCalls", 0).with("successCalls", 0)));
        }

        var todayQuotas = db.list("""
                select scope_key, allocated, case when minute_slot=? then requests else 0 end requests
                from ai_quota where charge_day = ?
                order by (scope_key='system') desc, allocated desc, scope_key limit 50
                """, now.getEpochSecond() / 60, today);

        var budgets = new Row()
                .with("dailyBudget", config.dailyBudget())
                .with("courseDailyBudget", config.courseDailyBudget())
                .with("userDailyBudget", config.userDailyBudget())
                .with("rpm", config.rpm())
                .with("courseRpm", config.courseRpm())
                .with("userRpm", config.userRpm());

        return Api.ok(new Row()
                .with("days", window)
                .with("configured", !providers.isEmpty())
                .with("providers", providers)
                .with("budgets", budgets)
                .with("summary", summary)
                .with("byProvider", byProvider)
                .with("lastSevenDays", week)
                .with("todayQuotas", todayQuotas));
    }

    @GetMapping("/calls")
    public Api<Page<Row>> calls(@RequestParam(defaultValue = "1") int page,
                                @RequestParam(defaultValue = "20") int size,
                                @RequestParam(required = false) String provider,
                                @RequestParam(required = false) String task,
                                @RequestParam(required = false) Integer days,
                                @RequestParam(required = false) Boolean pendingCostOnly) {
        Actor.require("ai.manage");
        var sql = new StringBuilder("""
                select id, trace_id, actor_id, course_id, task, template_version, data_type, capability,
                       provider, model, price_version, reserved, cost, input_tokens, output_tokens,
                       elapsed_ms, failure, created_at, finished_at
                from ai_call_log where 1=1
                """);
        var args = new ArrayList<Object>();
        if (days != null) {
            sql.append(" and created_at >= ?");
            args.add(db.now().minusSeconds(Math.clamp(days, 1, 90) * 86400L));
        }
        if (provider != null && !provider.isBlank()) {
            sql.append(" and provider = ?");
            args.add(provider.trim());
        }
        if (task != null && !task.isBlank()) {
            sql.append(" and task = ?");
            args.add(task.trim());
        }
        if (Boolean.TRUE.equals(pendingCostOnly)) {
            sql.append(" and cost is null and finished_at is not null");
        }
        sql.append(" order by created_at desc, id desc");
        return Api.ok(db.page(sql.toString(), page, size, args.toArray()));
    }
}
