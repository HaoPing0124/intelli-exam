package cn.intelliexam.ai.generation;

import cn.intelliexam.ai.material.VectorIndex;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class QuestionDraftValidatorTest {
    private final Map<Long, VectorIndex.ScoredChunk> authorized = Map.of(
            501L, new VectorIndex.ScoredChunk(501L, 10L, 100L, "第 3 页",
                    "死锁的四个必要条件是互斥、请求与保持、不可剥夺和循环等待。", 0.92)
    );

    @Test void acceptsValidSingleChoiceWithVerifiedCitation() {
        String json = """
                {
                  "kind": "SINGLE",
                  "stem": "以下哪项不属于死锁的四个必要条件？",
                  "difficulty": "EASY",
                  "points": 2,
                  "options": [
                    {"id": "A", "content": "互斥"},
                    {"id": "B", "content": "抢占调度"},
                    {"id": "C", "content": "循环等待"}
                  ],
                  "correct": ["B"],
                  "explanation": "死锁四个必要条件为互斥、请求与保持、不可剥夺和循环等待。",
                  "citations": [{"chunkId": 501, "quote": "死锁的四个必要条件是互斥、请求与保持、不可剥夺和循环等待"}]
                }
                """;
        var res = QuestionDraftValidator.parseAndValidate(json, "SINGLE", authorized, true);
        assertThat(res.valid()).isTrue();
        assertThat(res.citations()).hasSize(1);
        assertThat(res.citations().getFirst().location()).isEqualTo("第 3 页");
        assertThat(res.citations().getFirst().offset()).isEqualTo(0);
    }

    @Test void rejectsForgedCitationAndMisquotedText() {
        String forged = """
                {
                  "kind": "TRUE_FALSE",
                  "stem": "死锁只有两个必要条件。",
                  "difficulty": "EASY",
                  "points": 1,
                  "options": [{"id": "T", "content": "正确"}, {"id": "F", "content": "错误"}],
                  "correct": ["F"],
                  "explanation": "实际有四个必要条件。",
                  "citations": [
                    {"chunkId": 999, "quote": "跨课伪造片段"},
                    {"chunkId": 501, "quote": "这段文字在原文中根本不存在"}
                  ]
                }
                """;
        var res = QuestionDraftValidator.parseAndValidate(forged, "TRUE_FALSE", authorized, true);
        assertThat(res.valid()).isFalse();
        assertThat(res.evidenceInsufficient()).isTrue();
        assertThat(res.citations()).isEmpty();
        assertThat(res.errors()).anyMatch(e -> e.contains("#999")).anyMatch(e -> e.contains("未在片段 #501"));
    }

    @Test void validatesShortAnswerRubricSumAndMultipleChoiceRules() {
        String badShort = """
                {
                  "kind": "SHORT",
                  "stem": "简述死锁的四个必要条件。",
                  "difficulty": "MEDIUM",
                  "points": 10,
                  "referenceText": "互斥、请求与保持、不可剥夺、循环等待。",
                  "rubric": [{"id": "c1", "label": "写出四个条件", "points": 6}],
                  "explanation": "每条 2.5 分，共 10 分。",
                  "citations": [{"chunkId": 501, "quote": "互斥、请求与保持、不可剥夺和循环等待"}]
                }
                """;
        var res = QuestionDraftValidator.parseAndValidate(badShort, "SHORT", authorized, true);
        assertThat(res.valid()).isFalse();
        assertThat(res.errors()).anyMatch(e -> e.contains("采分点分值之和"));

        String badMulti = """
                {
                  "kind": "MULTIPLE",
                  "stem": "死锁条件有哪些？",
                  "difficulty": "MEDIUM",
                  "points": 3,
                  "options": [{"id": "A", "content": "互斥"}, {"id": "B", "content": "循环等待"}, {"id": "C", "content": "随机"}],
                  "correct": ["A"],
                  "explanation": "多选至少两个答案。",
                  "citations": [{"chunkId": 501, "quote": "死锁的四个必要条件"}]
                }
                """;
        var resMulti = QuestionDraftValidator.parseAndValidate(badMulti, "MULTIPLE", authorized, true);
        assertThat(resMulti.valid()).isFalse();
        assertThat(resMulti.errors()).anyMatch(e -> e.contains("多选题至少需要 2 个正确答案"));
    }

    @Test void handlesModelDeclaredInsufficientEvidence() {
        var res = QuestionDraftValidator.parseAndValidate("{\"insufficientEvidence\":true}", "SINGLE", authorized, true);
        assertThat(res.valid()).isFalse();
        assertThat(res.evidenceInsufficient()).isTrue();
        assertThat(res.payload()).isNull();
    }
}
