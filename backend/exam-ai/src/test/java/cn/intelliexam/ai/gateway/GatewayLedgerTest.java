package cn.intelliexam.ai.gateway;

import cn.intelliexam.common.Db;
import cn.intelliexam.common.Row;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static cn.intelliexam.ai.gateway.GatewayProperties.*;
import static cn.intelliexam.ai.gateway.ModelGateway.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GatewayLedgerTest {
    private static final Provider PROVIDER = new Provider(
            "p1", "https://api.example.com", "secret", "demo-model",
            Set.of(Capability.STRUCTURED, Capability.CHAT, Capability.EMBED),
            Set.of(Data.INSTRUCTION, Data.MATERIAL, Data.STATISTICS),
            "policy-v1", "price-v1",
            new BigDecimal("2.00"), new BigDecimal("8.00"), new BigDecimal("50.00"),
            30000, 2, 1024);

    private static final GatewayProperties CONFIG = new GatewayProperties(
            new BigDecimal("100.00"), new BigDecimal("30.00"), new BigDecimal("10.00"),
            60, 30, 10, List.of(PROVIDER));

    private static final Request REQUEST = new Request(
            7L, 10L, Data.INSTRUCTION, "paper.nl", "v1", "system prompt", "生成一份试卷");

    @Test
    void reservesAcrossFourScopesAndSettlesDifference() {
        Db db = mock(Db.class);
        Instant now = Instant.parse("2026-12-19T06:00:00Z");
        when(db.now()).thenReturn(now);
        when(db.one(contains("from ai_quota"), any(), any())).thenReturn(
                new Row().with("allocated", BigDecimal.ZERO).with("minuteSlot", 0L).with("requests", 0));
        when(db.count(contains("from ai_call_log"), any(), any())).thenReturn(0L);
        when(db.insert(contains("insert into ai_call_log"), any(Object[].class))).thenReturn(99L);
        when(db.update(contains("update ai_call_log"), any(Object[].class))).thenReturn(1);
        when(db.update(contains("update ai_quota set allocated=allocated+?"), any(Object[].class))).thenReturn(1);

        var ledger = new GatewayLedger(db, CONFIG);
        var ticket = ledger.reserve(REQUEST, "trace-1", PROVIDER, Capability.STRUCTURED);

        assertThat(ticket.id()).isEqualTo(99L);
        assertThat(ticket.scopes()).extracting(GatewayLedger.Scope::key)
                .containsExactly("system", "course/10", "user/7", "provider/p1");
        assertThat(ticket.reserved()).isPositive();

        ledger.finish(ticket, PROVIDER, new GatewayLedger.Tokens(100, 50), 320L, null);
        verify(db, times(4)).update(contains("allocated=allocated+? where"), any(Object[].class));
    }

    @Test
    void rejectsWhenRateLimitBudgetOrConcurrencyExceeded() {
        Db db = mock(Db.class);
        Instant now = Instant.parse("2026-12-19T06:00:00Z");
        long minute = now.getEpochSecond() / 60;
        when(db.now()).thenReturn(now);
        var ledger = new GatewayLedger(db, CONFIG);

        // 1. 触发每分钟限流
        when(db.one(contains("from ai_quota"), any(), any())).thenReturn(
                new Row().with("allocated", BigDecimal.ZERO).with("minuteSlot", minute).with("requests", 60));
        assertThatThrownBy(() -> ledger.reserve(REQUEST, "t1", PROVIDER, Capability.STRUCTURED))
                .isInstanceOf(Unavailable.class).hasMessage("AI_RATE_LIMIT");

        // 2. 触发日预算超限
        when(db.one(contains("from ai_quota"), any(), any())).thenReturn(
                new Row().with("allocated", new BigDecimal("100.00")).with("minuteSlot", 0L).with("requests", 0));
        assertThatThrownBy(() -> ledger.reserve(REQUEST, "t2", PROVIDER, Capability.STRUCTURED))
                .isInstanceOf(Unavailable.class).hasMessage("AI_BUDGET");

        // 3. 触发供应商并发上限
        when(db.one(contains("from ai_quota"), any(), any())).thenReturn(
                new Row().with("allocated", BigDecimal.ZERO).with("minuteSlot", 0L).with("requests", 0));
        when(db.count(contains("from ai_call_log"), any(), any())).thenReturn(2L);
        assertThatThrownBy(() -> ledger.reserve(REQUEST, "t3", PROVIDER, Capability.STRUCTURED))
                .isInstanceOf(Unavailable.class).hasMessage("AI_BUSY");
    }

    @Test
    void finishSkipsAdjustmentOnPendingCostAndThrowsOnAccountingMismatch() {
        Db db = mock(Db.class);
        var ledger = new GatewayLedger(db, CONFIG);
        var ticket = new GatewayLedger.Ticket(
                55L, java.time.LocalDate.of(2026, 12, 19),
                List.of(new GatewayLedger.Scope("system", BigDecimal.TEN, 10)),
                new BigDecimal("0.01"));

        // tokens 为 null（调用失败或上游未返用量）时保留预占金额不回滚
        when(db.update(contains("update ai_call_log"), any(Object[].class))).thenReturn(1);
        ledger.finish(ticket, PROVIDER, null, 150L, "AI_TIMEOUT");
        verify(db, never()).update(contains("update ai_quota set allocated=allocated+?"), any(Object[].class));

        // 结算冲正若未命中配额行则抛 AI_ACCOUNTING
        when(db.update(contains("update ai_quota set allocated=allocated+?"), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> ledger.finish(ticket, PROVIDER, new GatewayLedger.Tokens(10, 5), 120L, null))
                .isInstanceOf(Unavailable.class).hasMessage("AI_ACCOUNTING");
    }
}
