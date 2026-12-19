package cn.intelliexam.ai.paper;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.paper.Inventory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class NlPaperServiceTest {
    private final NlPaperService service = new NlPaperService(null, null, null, null);

    @Test void parsesValidBlueprintAndStripsUnauthorizedPointsAndChecksStock() {
        var stock = new Inventory.Summary(
                35,
                Map.of(
                        "SINGLE", Map.of("EASY", 10, "MEDIUM", 10, "HARD", 2),
                        "MULTIPLE", Map.of("EASY", 5, "MEDIUM", 5, "HARD", 3)),
                Map.of(101L, 12, 102L, 0),
                1.5);
        String modelJson = """
                {
                  "title": "C 语言期末试卷",
                  "minutes": 90,
                  "total": 100,
                  "basis": "COUNT",
                  "ratios": [30, 50, 20],
                  "bands": [
                    {"kind": "SINGLE", "count": 25, "points": 2, "minimum": [0, 0, 5]},
                    {"kind": "MULTIPLE", "count": 10, "points": 5, "minimum": [0, 0, 0]}
                  ],
                  "quotas": [
                    {"pointId": 101, "basis": "SCORE", "minimum": 20},
                    {"pointId": 102, "basis": "COUNT", "minimum": 2},
                    {"pointId": 999, "basis": "SCORE", "minimum": 10}
                  ],
                  "avoidLast": true,
                  "ambiguities": ["困难 20% 未说明按题量还是分值，默认按题量 COUNT"],
                  "assumptions": ["单选与多选分值按 2 分与 5 分补齐"]
                }
                """;
        var proposal = service.sanitizeAndBuild(modelJson, stock,
                Map.of(101L, "指针", 102L, "数组"), false, "demo", "trace-1");

        assertThat(proposal.title()).isEqualTo("C 语言期末试卷");
        assertThat(proposal.minutes()).isEqualTo(90);
        assertThat(proposal.rule().total()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(proposal.rule().include()).isEmpty();
        assertThat(proposal.rule().exclude()).isEmpty();
        assertThat(proposal.rule().quotas()).extracting("pointId").containsExactly(101L, 102L);
        assertThat(proposal.optimization().algorithm()).isEqualTo(cn.intelliexam.paper.Quality.Method.GENETIC);
        assertThat(proposal.optimization().avoidLast()).isTrue();
        assertThat(proposal.ambiguities()).hasSize(1);
        assertThat(proposal.assumptions()).hasSize(1);
        assertThat(proposal.inventoryWarnings())
                .anyMatch(w -> w.contains("#999"))
                .anyMatch(w -> w.contains("单选库存仅 22"))
                .anyMatch(w -> w.contains("数组"));
    }

    @Test void rejectsMalformedOrEmptyBandOutput() {
        var stock = new Inventory.Summary(10, Map.of(), Map.of(), 0);
        assertThatThrownBy(() -> service.sanitizeAndBuild("not json", stock, Map.of(), false, "m", "t"))
                .isInstanceOf(ModelGateway.Unavailable.class).hasMessage("AI_INVALID_OUTPUT");
        assertThatThrownBy(() -> service.sanitizeAndBuild("{\"title\":\"x\",\"bands\":[]}", stock, Map.of(), false, "m", "t"))
                .isInstanceOf(ModelGateway.Unavailable.class).hasMessage("AI_INVALID_OUTPUT");
    }
}
