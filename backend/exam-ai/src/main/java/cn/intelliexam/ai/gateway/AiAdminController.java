package cn.intelliexam.ai.gateway;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Db;
import cn.intelliexam.common.Page;
import cn.intelliexam.common.Row;
import cn.intelliexam.security.Actor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneOffset;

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

        var todayQuotas = db.list("""
                select scope_key, allocated, requests from ai_quota
                where charge_day = ? order by allocated desc limit 50
                """, today);

        var budgets = new Row()
                .with("dailyBudget", config.dailyBudget())
                .with("courseDailyBudget", config.courseDailyBudget())
                .with("userDailyBudget", config.userDailyBudget())
                .with("rpm", config.rpm())
                .with("courseRpm", config.courseRpm())
                .with("userRpm", config.userRpm());

        return Api.ok(new Row()
                .with("days", window)
                .with("configured", !gateway.providerStatuses().isEmpty())
                .with("providers", gateway.providerStatuses())
                .with("budgets", budgets)
                .with("summary", summary)
                .with("byProvider", byProvider)
                .with("todayQuotas", todayQuotas));
    }

    @GetMapping("/calls")
    public Api<Page<Row>> calls(@RequestParam(defaultValue = "1") int page,
                                @RequestParam(defaultValue = "20") int size,
                                @RequestParam(required = false) String provider,
                                @RequestParam(required = false) String task,
                                @RequestParam(required = false) Boolean pendingCostOnly) {
        Actor.require("ai.manage");
        var sql = new StringBuilder("""
                select id, trace_id, actor_id, course_id, task, template_version, data_type, capability,
                       provider, model, price_version, reserved, cost, input_tokens, output_tokens,
                       elapsed_ms, failure, created_at, finished_at
                from ai_call_log where 1=1
                """);
        var args = new java.util.ArrayList<Object>();
        if (provider != null && !provider.isBlank()) {
            sql.append(" and provider = ?");
            args.add(provider.trim());
        }
        if (task != null && !task.isBlank()) {
            sql.append(" and task = ?");
            args.add(task.trim());
        }
        if (Boolean.TRUE.equals(pendingCostOnly)) {
            sql.append(" and cost is null");
        }
        sql.append(" order by created_at desc, id desc");
        return Api.ok(db.page(sql.toString(), page, size, args.toArray()));
    }
}
