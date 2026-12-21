package cn.intelliexam.ai.generation;

import cn.intelliexam.ai.material.VectorIndex;
import cn.intelliexam.question.QuestionInput;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.*;

/**
 * R10 / R18 出题草稿严格校验器。
 * 校验四题型结构（单选/多选/判断/简答）、选项与答案一致性、简答采分点合计，
 * 并逐条核验模型返回的 chunkId 与引文原文：
 * - 拒绝伪造或越权 chunkId；
 * - 拒绝在原文中找不到的拼凑引文；
 * - 启用课件溯源时，若无有效引文则标记证据不足、禁止输出确定答案。
 */
public final class QuestionDraftValidator {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> SUPPORTED_KINDS = Set.of("SINGLE", "MULTIPLE", "TRUE_FALSE", "SHORT");
    private static final Set<String> LEVELS = Set.of("EASY", "MEDIUM", "HARD");

    private QuestionDraftValidator() {}

    public record VerifiedCitation(long chunkId, long materialId, long versionId, String location,
                                   String quote, int offset) {}

    public record DraftPayload(String kind, String stem, String difficulty, BigDecimal points,
                               List<QuestionInput.Choice> options, List<String> correct,
                               String referenceText, String explanation, Boolean partialCredit,
                               List<QuestionInput.Criterion> rubric) {}

    public record ValidationResult(boolean valid, boolean evidenceInsufficient, DraftPayload payload,
                                   List<VerifiedCitation> citations, List<String> errors) {}

    public static ValidationResult parseAndValidate(String rawJson, String expectedKind,
                                                    Map<Long, VectorIndex.ScoredChunk> authorizedChunks,
                                                    boolean requireEvidence) {
        List<String> errors = new ArrayList<>();
        JsonNode root;
        try {
            root = JSON.readTree(rawJson);
            if (!root.isObject()) {
                return new ValidationResult(false, false, null, List.of(), List.of("模型返回内容不是 JSON 对象"));
            }
        } catch (tools.jackson.core.JacksonException e) {
            return new ValidationResult(false, false, null, List.of(), List.of("模型返回内容不是合法 JSON"));
        }

        if (root.path("insufficientEvidence").asBoolean(false)) {
            return new ValidationResult(false, true, null, List.of(), List.of("授权课件证据不足，已拒绝生成确定答案"));
        }

        String kind = root.path("kind").asString(expectedKind == null ? "" : expectedKind).trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_KINDS.contains(kind)) {
            errors.add("题型无效，仅支持 SINGLE / MULTIPLE / TRUE_FALSE / SHORT");
        } else if (expectedKind != null && !expectedKind.isBlank() && !expectedKind.equalsIgnoreCase(kind)) {
            errors.add("生成题型与请求题型不一致");
        }

        String stem = cleanText(root.path("stem").asString(""));
        if (stem.isBlank() || stem.length() > 4000) errors.add("题干不能为空且不超过 4000 字");

        String difficulty = root.path("difficulty").asString("MEDIUM").trim().toUpperCase(Locale.ROOT);
        if (!LEVELS.contains(difficulty)) difficulty = "MEDIUM";

        BigDecimal points = parsePositiveDecimal(root.path("points"), BigDecimal.valueOf("SHORT".equals(kind) ? 10 : 2));
        String explanation = cleanText(root.path("explanation").asString(""));
        if (explanation.isBlank()) errors.add("缺少题目解析");

        List<QuestionInput.Choice> options = new ArrayList<>();
        Set<String> optionIds = new LinkedHashSet<>();
        JsonNode optNode = root.path("options");
        if (optNode.isArray()) {
            for (JsonNode o : optNode) {
                String id = cleanText(o.path("id").asString(""));
                String content = cleanText(o.path("content").asString(""));
                if (!id.isBlank() && !content.isBlank() && optionIds.add(id)) {
                    options.add(new QuestionInput.Choice(id, content));
                }
            }
        }

        List<String> correct = new ArrayList<>();
        JsonNode corrNode = root.path("correct");
        if (corrNode.isArray()) {
            for (JsonNode c : corrNode) {
                String id = cleanText(c.asString(""));
                if (!id.isBlank() && !correct.contains(id)) correct.add(id);
            }
        }

        String referenceText = cleanText(root.path("referenceText").asString(""));
        List<QuestionInput.Criterion> rubric = new ArrayList<>();
        JsonNode rubNode = root.path("rubric");
        if (rubNode.isArray()) {
            int idx = 0;
            for (JsonNode r : rubNode) {
                String id = cleanText(r.path("id").asString("c_" + (++idx)));
                String label = cleanText(r.path("label").asString(""));
                BigDecimal pts = parsePositiveDecimal(r.path("points"), null);
                if (!label.isBlank() && pts != null) {
                    rubric.add(new QuestionInput.Criterion(
                            id, label, pts,
                            cleanText(r.path("equivalents").asString("")),
                            cleanText(r.path("deduction").asString("")),
                            parseNonNegativeDecimal(r.path("maxDeduction"))));
                }
            }
        }

        // 四题型强制业务规则校验（V2.0 第 05 节）
        switch (kind) {
            case "SINGLE" -> {
                if (options.size() < 2) errors.add("单选题至少需要 2 个有效选项");
                if (correct.size() != 1) errors.add("单选题必须有且仅有 1 个正确答案");
                if (correct.stream().anyMatch(c -> !optionIds.contains(c))) errors.add("正确答案必须属于选项列表");
            }
            case "MULTIPLE" -> {
                if (options.size() < 3) errors.add("多选题至少需要 3 个有效选项");
                if (correct.size() < 2) errors.add("多选题至少需要 2 个正确答案");
                if (correct.stream().anyMatch(c -> !optionIds.contains(c))) errors.add("多选正确答案必须全部属于选项列表");
            }
            case "TRUE_FALSE" -> {
                if (options.size() != 2) errors.add("判断题必须恰好包含 2 个选项");
                if (correct.size() != 1 || !optionIds.contains(correct.getFirst())) {
                    errors.add("判断题必须有且仅有 1 个有效正确答案");
                }
            }
            case "SHORT" -> {
                if (referenceText.isBlank()) errors.add("简答题必须提供参考答案");
                if (rubric.isEmpty()) {
                    errors.add("简答题必须包含评分采分点");
                } else {
                    BigDecimal sum = rubric.stream().map(QuestionInput.Criterion::points)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (sum.compareTo(points) != 0) {
                        errors.add("简答题采分点分值之和（" + sum + "）必须等于题目满分（" + points + "）");
                    }
                }
            }
            default -> { /* already recorded */ }
        }

        // R18 引文原文核验（禁止伪造 chunkId 或拼凑不存在的引文）
        List<VerifiedCitation> citations = new ArrayList<>();
        JsonNode citNode = root.path("citations");
        if (citNode.isArray()) {
            for (JsonNode c : citNode) {
                long chunkId = c.path("chunkId").asLong(-1);
                String quote = cleanText(c.path("quote").asString(""));
                if (chunkId <= 0 || quote.length() < 4) {
                    errors.add("存在缺少片段编号或过短的引文条目");
                    continue;
                }
                var chunk = authorizedChunks == null ? null : authorizedChunks.get(chunkId);
                if (chunk == null) {
                    errors.add("引文片段 #" + chunkId + " 不在本次授权检索结果内（疑似伪造或跨课引文）");
                    continue;
                }
                int offset = locateQuote(chunk.content(), quote);
                if (offset < 0) {
                    errors.add("引文未在片段 #" + chunkId + " 原文中匹配到");
                    continue;
                }
                String storedQuote = quote.length() > 580 ? quote.substring(0, 580) : quote;
                citations.add(new VerifiedCitation(chunk.chunkId(), chunk.materialId(), chunk.versionId(),
                        chunk.location(), storedQuote, offset));
            }
        }
        boolean evidenceInsufficient = requireEvidence && citations.isEmpty();
        if (evidenceInsufficient) {
            errors.add("未核验到有效的授权课件出处引文，请补充课件或人工核对");
        }

        var payload = new DraftPayload(kind, stem, difficulty, points, options, correct,
                referenceText, explanation, "MULTIPLE".equals(kind) ? Boolean.FALSE : null, rubric);
        return new ValidationResult(errors.isEmpty(), evidenceInsufficient, payload, citations, errors);
    }

    /** 在原文中定位引文（支持空白字符归一化匹配），找不到返回 -1。 */
    static int locateQuote(String source, String quote) {
        if (source == null || quote == null || quote.isBlank()) return -1;
        int exact = source.indexOf(quote);
        if (exact >= 0) return exact;
        String normSource = source.replaceAll("\\s+", " ");
        String normQuote = quote.replaceAll("\\s+", " ").trim();
        return normSource.indexOf(normQuote);
    }

    private static String cleanText(String s) {
        return s == null ? "" : s.replace("\u0000", "").trim();
    }

    private static BigDecimal parsePositiveDecimal(JsonNode node, BigDecimal fallback) {
        if (node == null || node.isMissingNode() || node.isNull()) return fallback;
        try {
            BigDecimal v = new BigDecimal(node.asString().trim());
            if (v.signum() <= 0 || v.scale() > 2 || v.compareTo(BigDecimal.valueOf(1000)) > 0) return fallback;
            return v;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static BigDecimal parseNonNegativeDecimal(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        try {
            BigDecimal v = new BigDecimal(node.asString().trim());
            return v.signum() >= 0 && v.scale() <= 2 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
