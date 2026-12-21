package cn.intelliexam.ai.generation;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.ai.material.MaterialService;
import cn.intelliexam.common.Db;
import cn.intelliexam.common.Problem;
import cn.intelliexam.common.Row;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.question.QuestionService;
import cn.intelliexam.security.Actor;
import cn.intelliexam.security.Audit;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class QuestionGenerationServiceTest {
    private Db db;
    private CourseAccess access;
    private QuestionService questionService;
    private Audit audit;
    private QuestionGenerationService service;

    @BeforeEach
    void setUp() {
        db = mock(Db.class);
        access = mock(CourseAccess.class);
        questionService = mock(QuestionService.class);
        audit = mock(Audit.class);
        service = new QuestionGenerationService(
                mock(ModelGateway.class), mock(MaterialService.class),
                questionService, access, db, audit);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new Actor(7L, "sid-1", "TEACHER", "TEACHER", Set.of("ai.teach", "question.manage")), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void approveWritesQuestionLinksEvidenceAndAudits() {
        String payloadJson = """
                {"kind":"SINGLE","stem":"动态规划的核心特征是什么？","difficulty":"MEDIUM","points":2,
                 "options":[{"code":"A","content":"最优子结构"},{"code":"B","content":"随机游走"}],
                 "correct":["A"],"explanation":"课件原文说明"}
                """;
        when(db.one(contains("from ai_generation_draft"), eq(42L))).thenReturn(
                new Row().with("id", 42L).with("courseId", 5L).with("bankId", 9L)
                        .with("status", "DRAFT").with("payloadJson", payloadJson).with("traceId", "tr-42"));
        when(questionService.save(isNull(), any())).thenReturn(
                new Row().with("id", 500L).with("versionId", 501L));

        Row res = service.approve(42L, List.of(100L));

        assertThat(res.str("draftId")).isEqualTo("42");
        assertThat(res.str("questionId")).isEqualTo("500");
        assertThat(res.str("versionId")).isEqualTo("501");
        verify(db).update(contains("set status='APPROVED'"), eq(500L), eq(501L), eq(7L), eq(42L));
        verify(db).update(contains("update question_evidence"), eq(500L), eq(501L), eq(42L));
        verify(audit).record(eq("AI_QUESTION_APPROVE"), eq("42"), contains("questionId=500"));
    }

    @Test
    void approveAndRejectBlockAlreadyProcessedDrafts() {
        when(db.one(contains("from ai_generation_draft"), eq(43L))).thenReturn(
                new Row().with("id", 43L).with("courseId", 5L).with("status", "APPROVED"));
        assertThatThrownBy(() -> service.approve(43L, List.of())).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> service.reject(43L)).isInstanceOf(Problem.class);

        when(db.one(contains("from ai_generation_draft"), eq(44L))).thenReturn(
                new Row().with("id", 44L).with("courseId", 5L).with("status", "DRAFT"));
        service.reject(44L);
        verify(db).update(contains("set status='REJECTED'"), eq(7L), eq(44L));
    }
}
