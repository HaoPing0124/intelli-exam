package cn.intelliexam.ai.material;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.common.Db;
import cn.intelliexam.common.Problem;
import cn.intelliexam.common.Row;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.question.ObjectStore;
import cn.intelliexam.security.Actor;
import cn.intelliexam.security.Audit;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MaterialServiceTest {
    private Db db;
    private CourseAccess access;
    private ObjectStore store;
    private ModelGateway gateway;
    private Audit audit;
    private TransactionTemplate tx;
    private MaterialService service;

    @BeforeEach
    void setUp() {
        db = mock(Db.class);
        access = mock(CourseAccess.class);
        store = mock(ObjectStore.class);
        gateway = mock(ModelGateway.class);
        audit = mock(Audit.class);
        tx = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            Consumer<Object> action = inv.getArgument(0);
            action.accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        when(tx.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(null);
        });
        service = new MaterialService(db, access, store, gateway, audit, tx);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new Actor(7L, "sid-1", "TEACHER", "TEACHER", Set.of("ai.teach")), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void searchFallsBackToLexicalWhenEmbeddingUnavailable() {
        when(gateway.embedRoute(ModelGateway.Data.MATERIAL))
                .thenReturn(new ModelGateway.Route(false, "", ""));
        when(db.list(contains("from material_chunk"), any(Object[].class))).thenReturn(List.of(
                new Row().with("id", 101L).with("materialId", 11L).with("versionId", 21L)
                        .with("location", "第 2 页").with("content", "动态规划具有最优子结构和重叠子问题两大核心特征")
                        .with("embeddingModel", null).with("embeddingJson", null)
        ));

        var res = service.search(new MaterialService.SearchRequest(5L, "最优子结构 重叠子问题", null, 3));
        assertThat(res.mode()).isEqualTo("LEXICAL_FALLBACK");
        assertThat(res.chunks()).hasSize(1);
        assertThat(res.chunks().getFirst().chunkId()).isEqualTo(101L);
    }

    @Test
    void revokeBlocksFutureReadsAndAudits() {
        when(db.one(contains("from material where id=?"), eq(11L)))
                .thenReturn(new Row().with("id", 11L).with("courseId", 5L).with("revokedAt", null));

        service.revoke(11L);

        verify(access).teacher(5L);
        verify(db).update(contains("set revoked_at=utc_timestamp(3)"), eq(11L));
        verify(db).update(contains("set status='REVOKED'"), eq(11L));
        verify(db).update(contains("set deleted_at=utc_timestamp(3)"), eq(11L));
        verify(audit).record(eq("MATERIAL_REVOKE"), eq("11"), anyString());
    }

    @Test
    void readChunkReturnsAccessibleOrBlockedReasonAnd404WhenMissing() {
        // 正常有效切片
        when(db.list(contains("from material_chunk c"), eq(101L))).thenReturn(List.of(
                new Row().with("id", 101L).with("materialId", 11L).with("versionId", 21L)
                        .with("courseId", 5L).with("location", "第 3 页").with("charOffset", 12)
                        .with("content", "状态转移方程").with("deletedAt", null)
                        .with("title", "算法课件").with("revokedAt", null)
        ));
        Row ok = service.readChunk(101L);
        assertThat(ok.get("accessible")).isEqualTo(true);
        assertThat(ok.str("content")).isEqualTo("状态转移方程");

        // 已撤权切片返回阻断标记而非原文
        when(db.list(contains("from material_chunk c"), eq(102L))).thenReturn(List.of(
                new Row().with("id", 102L).with("materialId", 11L).with("versionId", 21L)
                        .with("courseId", 5L).with("location", "第 3 页").with("charOffset", 12)
                        .with("content", "机密原文").with("deletedAt", Instant.now())
                        .with("title", "算法课件").with("revokedAt", Instant.now())
        ));
        Row blocked = service.readChunk(102L);
        assertThat(blocked.get("accessible")).isEqualTo(false);
        assertThat(blocked.containsKey("content")).isFalse();

        // 不存在的切片抛出 404
        when(db.list(contains("from material_chunk c"), eq(999L))).thenReturn(List.of());
        assertThatThrownBy(() -> service.readChunk(999L)).isInstanceOf(Problem.class);
    }
}
