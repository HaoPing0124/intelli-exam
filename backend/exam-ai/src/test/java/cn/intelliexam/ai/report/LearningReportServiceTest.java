package cn.intelliexam.ai.report;

import cn.intelliexam.ai.report.MetricRenderer.Finding;
import cn.intelliexam.ai.report.MetricRenderer.Metric;
import cn.intelliexam.common.Row;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LearningReportServiceTest {

    @Test
    void metricRendererInjectsAuthoritativeValuesAndBlocksUnknownMetricIds() {
        Map<String, Metric> catalog = new LinkedHashMap<>();
        catalog.put("mean_score", new Metric("mean_score", "平均分", "78.5", "分"));
        catalog.put("pass_rate", new Metric("pass_rate", "及格率", "85", "%"));

        var rendered = MetricRenderer.render(
                "本次考试平均 {{mean_score}}",
                "及格率达到 {{pass_rate}}，伪造指标 {{hallucinated_metric}}。",
                List.of(new Finding("整体表现", "均值 {{mean_score}}", List.of("mean_score", "forged_id"))),
                List.of("巩固薄弱知识点，目标提升 {{pass_rate}}"),
                catalog);

        assertEquals("本次考试平均 78.5分", rendered.headline());
        assertTrue(rendered.overview().contains("85%"));
        assertTrue(rendered.overview().contains("[未知指标已拦截]"));
        assertEquals(List.of("mean_score"), rendered.findings().get(0).metricIds());
        assertTrue(rendered.strippedMetricIds().contains("hallucinated_metric"));
        assertTrue(rendered.strippedMetricIds().contains("forged_id"));
    }

    @Test
    void buildTeacherMetricsExtractsSummaryAndSortsWeakestKnowledgePoints() {
        Map<String, Object> stats = Map.of(
                "fullScore", BigDecimal.valueOf(100),
                "passScore", BigDecimal.valueOf(60),
                "summary", Map.of(
                        "eligible", 40,
                        "participants", 38,
                        "absent", 2,
                        "mean", 76.2,
                        "median", 78.0,
                        "standardDeviation", 11.4,
                        "passRate", 84.2,
                        "excellentRate", 21.1,
                        "maximum", 96,
                        "minimum", 42
                ),
                "knowledge", List.of(
                        Map.of("label", "进程调度", "rate", 82.0),
                        Map.of("label", "虚拟内存", "rate", 48.5)
                ),
                "kinds", List.of(Map.of("id", "SINGLE", "rate", 88.0))
        );

        var metrics = LearningReportService.buildTeacherMetrics(stats);
        assertEquals("76.2", metrics.get("mean_score").value());
        assertEquals("薄弱知识点-虚拟内存", metrics.get("weak_point_1").label());
        assertEquals("48.5", metrics.get("weak_point_1").value());
        assertEquals("88", metrics.get("kind_rate_single").value());
    }

    @Test
    void buildStudentMetricsComputesAggregatedRatesWithoutRawAnswers() {
        List<Row> scores = List.of(
                new Row().with("total", BigDecimal.valueOf(80)).with("fullScore", BigDecimal.valueOf(100)).with("passScore", BigDecimal.valueOf(60)),
                new Row().with("total", BigDecimal.valueOf(60)).with("fullScore", BigDecimal.valueOf(100)).with("passScore", BigDecimal.valueOf(60))
        );
        List<Row> wrong = List.of(new Row().with("totalWrong", 5).with("masteredWrong", 2));
        List<Row> weak = List.of(new Row().with("pointPath", "计算机网络 / TCP拥塞控制").with("wrongCount", 3));

        var metrics = LearningReportService.buildStudentMetrics(scores, wrong, weak);
        assertEquals("2", metrics.get("published_exam_count").value());
        assertEquals("70.0", metrics.get("student_avg_rate").value());
        assertEquals("80.0", metrics.get("student_latest_rate").value());
        assertEquals("5", metrics.get("wrong_total").value());
        assertEquals("高频错题知识点-计算机网络 / TCP拥塞控制", metrics.get("student_weak_point_1").label());
    }
}
