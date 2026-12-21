package cn.intelliexam.ai.report;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * R12 后端指标渲染器：
 * 所有展示给教师或学生的数字均由后端统计指标表注入，禁止模型自行编造数值或引用未授权的指标 ID。
 */
public final class MetricRenderer {
    private static final Pattern TOKEN = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}");

    private MetricRenderer() {}

    public record Metric(String id, String label, String value, String unit) {
        public String formatted() {
            return unit == null || unit.isBlank() ? value : value + unit;
        }
    }

    public record Finding(String title, String detail, List<String> metricIds) {}

    public record RenderedReport(
            String headline,
            String overview,
            List<Finding> findings,
            List<String> recommendations,
            List<String> strippedMetricIds) {}

    /**
     * 将文本中的 {{metric_id}} 替换为后端授权指标表的真实格式化值；
     * 若引用了不存在的指标 ID，则替换为“[未知指标已拦截]”并记录到 stripped。
     */
    public static String renderText(String text, Map<String, Metric> catalog, Set<String> stripped) {
        if (text == null || text.isBlank()) return "";
        Matcher m = TOKEN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String id = m.group(1);
            Metric metric = catalog.get(id);
            String replacement;
            if (metric != null) {
                replacement = metric.formatted();
            } else {
                stripped.add(id);
                replacement = "[未知指标已拦截]";
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** 校验并渲染完整报告结构，剔除未授权的 metricIds。 */
    public static RenderedReport render(
            String headline,
            String overview,
            List<Finding> rawFindings,
            List<String> rawRecommendations,
            Map<String, Metric> catalog) {
        Set<String> stripped = new LinkedHashSet<>();
        String renderedHeadline = renderText(headline, catalog, stripped);
        String renderedOverview = renderText(overview, catalog, stripped);
        List<Finding> findings = new ArrayList<>();
        if (rawFindings != null) {
            for (Finding f : rawFindings) {
                if (f == null) continue;
                List<String> validIds = new ArrayList<>();
                if (f.metricIds() != null) {
                    for (String id : f.metricIds()) {
                        if (catalog.containsKey(id)) {
                            validIds.add(id);
                        } else if (id != null && !id.isBlank()) {
                            stripped.add(id);
                        }
                    }
                }
                findings.add(new Finding(
                        renderText(f.title(), catalog, stripped),
                        renderText(f.detail(), catalog, stripped),
                        validIds));
            }
        }
        List<String> recs = new ArrayList<>();
        if (rawRecommendations != null) {
            for (String r : rawRecommendations) {
                if (r != null && !r.isBlank()) {
                    recs.add(renderText(r, catalog, stripped));
                }
            }
        }
        return new RenderedReport(renderedHeadline, renderedOverview, findings, recs, List.copyOf(stripped));
    }
}
