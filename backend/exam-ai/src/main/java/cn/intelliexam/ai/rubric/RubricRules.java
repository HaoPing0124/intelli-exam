package cn.intelliexam.ai.rubric;

import cn.intelliexam.common.Row;
import cn.intelliexam.question.QuestionInput.Criterion;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

/** 不修补模型的分值和证据。任一项不合法，整份建议作废。 */
final class RubricRules {
    private RubricRules() {}
    private static final JsonMapper STRICT = JsonMapper.builder()
        .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
            DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES, DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
        .build();

    record RubricEvidence(String id, boolean hit, Integer start, Integer end, String quote,
                BigDecimal score, BigDecimal deduction, String reason, String suggestion, boolean review) {
        RubricEvidence identified(String originalId) {
            return new RubricEvidence(originalId, hit, start, end, quote, score, deduction, reason, suggestion, review);
        }
    }

    record Proposal(BigDecimal total, BigDecimal confidence, List<RubricEvidence> items) {
        boolean needsEvidence() {
            return items.stream().anyMatch(i -> !i.hit() || i.review());
        }
    }

    // v2 只要求模型逐字引用。唯一匹配时由服务端计算 UTF-16 区间，绝不猜测多处匹配的来源。
    private record QuotedItem(String id, boolean hit, String quote, BigDecimal score, BigDecimal deduction,
                              String reason, String suggestion, boolean review) {
        RubricEvidence locate(String answer) {
            Integer start = null, end = null;
            if (hit) {
                check(!RubricInput.empty(quote) && quote.length() <= 500);
                start = answer.indexOf(quote);
                check(start >= 0 && answer.indexOf(quote, start + 1) < 0);
                end = start + quote.length();
            }
            return new RubricEvidence(id, hit, start, end, quote, score, deduction, reason, suggestion, review);
        }
    }
    private record QuotedProposal(BigDecimal total, BigDecimal confidence, List<QuotedItem> items) {}

    private static void check(boolean condition) {
        if (!condition) throw new IllegalArgumentException("评分表或分项依据无效");
    }

    private static long cents(BigDecimal value) {
        check(value != null && value.signum() >= 0 && value.scale() <= 2 && value.scale() >= 0
            && value.precision() <= 10);
        return value.movePointRight(2).longValueExact();
    }

    private static String condition(String value) {
        return Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Z}\\p{P}\\p{M}]+", "");
    }

    /** 与阅卷页 scaledCriteria 一致，余数相同时优先原表中靠前的项。 */
    static List<Criterion> scale(List<Criterion> rubric, BigDecimal original, BigDecimal points) {
        long base = cents(original), target = cents(points);
        check(base > 0 && base <= 1_000_000 && target > 0 && target <= 9_999_999_999L
            && rubric != null && !rubric.isEmpty() && rubric.size() <= 30);
        Set<String> ids = new HashSet<>();
        long sum = 0;
        for (Criterion c : rubric) {
            check(c != null && c.id() != null && c.id().matches("[a-zA-Z0-9_-]{1,40}") && ids.add(c.id()));
            check(!RubricInput.empty(c.label()) && c.label().length() <= 600 && cents(c.points()) > 0);
            check(Objects.toString(c.equivalents(), "").length() <= 1000 && Objects.toString(c.deduction(), "").length() <= 500);
            long cap = c.maxDeduction() == null ? 0 : cents(c.maxDeduction());
            check(cap <= cents(c.points()) && (cap == 0 || !condition(c.deduction()).isEmpty()));
            sum += cents(c.points());
        }
        check(sum == base);
        long[] values = new long[rubric.size()], remainders = new long[rubric.size()];
        List<Integer> order = new ArrayList<>();
        long remaining = target;
        for (int i = 0; i < rubric.size(); i++) {
            long weighted = cents(rubric.get(i).points()) * target;
            values[i] = weighted / base;
            remainders[i] = weighted % base;
            remaining -= values[i];
            order.add(i);
        }
        order.sort(Comparator.<Integer>comparingLong(i -> remainders[i]).reversed());
        for (int i = 0; i < remaining; i++) values[order.get(i)]++;
        List<Criterion> scaled = new ArrayList<>();
        for (int i = 0; i < rubric.size(); i++) {
            Criterion c = rubric.get(i);
            long max = c.maxDeduction() == null ? 0 : cents(c.maxDeduction());
            long cap = Math.min(values[i], (max * target + base / 2) / base);
            check(values[i] > 0);
            scaled.add(new Criterion(c.id(), c.label(), BigDecimal.valueOf(values[i], 2),
                c.equivalents(), c.deduction(), BigDecimal.valueOf(cap, 2)));
        }
        return List.copyOf(scaled);
    }

    private static boolean text(String value) {
        return !RubricInput.empty(value) && value.length() <= 500 && !RubricInput.suspicious(value)
            && !Set.of("依据", "复核建议", "理由", "建议", "待填写").contains(value.strip())
            && !value.contains("<") && !value.contains(">") && !value.contains(RubricInput.MASK);
    }

    static Proposal validate(String reply, List<Criterion> rubric, String answer) {
        check(reply != null && reply.length() <= 65536 && !RubricInput.empty(answer) && !rubric.isEmpty());
        // 禁止数字转字符串、布尔值转数值等宽松转换。直接读取原文中的 BigDecimal，避免树节点浮点舍入。
        var tree = STRICT.readTree(reply);
        check(tree != null && tree.path("total").isNumber() && tree.path("confidence").isNumber()
            && tree.path("items").isArray() && tree.path("items").size() == rubric.size());
        // 两种结构不可混用。供应商显式返回偏移时必须原样核验，错误偏移不得通过改按引文定位来修补。
        boolean offsets = tree.path("items").get(0).has("start") || tree.path("items").get(0).has("end");
        for (var item : tree.path("items")) {
            for (var key : List.of("id", "quote", "reason", "suggestion")) check(item.path(key).isString());
            for (var key : List.of("start", "end"))
                check(offsets ? item.path(key).isNull() || item.path(key).isIntegralNumber() : !item.has(key));
            check(item.path("hit").isBoolean() && item.path("review").isBoolean()
                && item.path("score").isNumber() && item.path("deduction").isNumber());
        }
        if (offsets) return verify(STRICT.readValue(reply, Proposal.class), rubric, answer);
        var parsed = STRICT.readValue(reply, QuotedProposal.class);
        return verify(new Proposal(parsed.total(), parsed.confidence(),
            parsed.items().stream().map(v -> v.locate(answer)).toList()), rubric, answer);
    }

    private static Proposal verify(Proposal proposal, List<Criterion> rubric, String answer) {
        check(!RubricInput.empty(answer) && !rubric.isEmpty() && proposal.items().size() == rubric.size());
        check(proposal.confidence() != null && proposal.confidence().scale() >= 0 && proposal.confidence().scale() <= 6
            && proposal.confidence().signum() >= 0 && proposal.confidence().compareTo(BigDecimal.ONE) <= 0);
        Map<String, RubricEvidence> pending = new HashMap<>();
        for (var item : proposal.items()) check(item != null && pending.put(item.id(), item) == null);
        long sum = 0;
        List<RubricEvidence> ordered = new ArrayList<>(), penalties = new ArrayList<>();
        Set<String> conditions = new HashSet<>();
        for (var c : rubric) {
            var item = pending.remove(c.id());
            check(item != null && text(item.reason()) && text(item.suggestion()) && item.quote() != null);
            long score = cents(item.score()), deduction = cents(item.deduction());
            check(score <= cents(c.points()) && deduction <= cents(c.maxDeduction()));
            if (item.hit()) {
                check(score + deduction == cents(c.points()));
                check(item.start() != null && item.end() != null && item.start() >= 0
                    && item.end() > item.start() && item.end() <= answer.length());
                String quote = item.quote();
                check(!RubricInput.empty(quote) && quote.length() <= 500 && !quote.contains(RubricInput.MASK)
                    && !Character.isLowSurrogate(quote.charAt(0)) && !Character.isHighSurrogate(quote.charAt(quote.length() - 1))
                    && answer.substring(item.start(), item.end()).equals(quote));
            } else {
                check(score == 0 && deduction == 0 && item.start() == null && item.end() == null && item.quote().isEmpty());
            }
            if (deduction > 0) {
                String trigger = condition(c.deduction());
                check(!trigger.isEmpty() && conditions.add(trigger));
                for (RubricEvidence other : penalties) check(item.end() <= other.start() || item.start() >= other.end());
                penalties.add(item);
            }
            ordered.add(item);
            sum += score;
        }
        check(pending.isEmpty() && cents(proposal.total()) == sum);
        return new Proposal(proposal.total(), proposal.confidence(), List.copyOf(ordered));
    }

    /** 模型看到的是脱敏文本及临时编号。按评分表顺序映回原 ID，再对原表和原文复验。 */
    static Proposal restore(String reply, RubricInput input, List<Criterion> originals, Row row) {
        var model = validate(reply, input.rubric(), input.answer());
        var items = new ArrayList<RubricEvidence>();
        for (int i = 0; i < model.items().size(); i++) items.add(model.items().get(i).identified(originals.get(i).id()));
        return review(new Proposal(model.total(), model.confidence(), items), input, originals, row);
    }

    /** 已保存建议的复用也必须符合当前遮盖边界，不可经由理由、反馈或引文泄漏身份。 */
    static Proposal review(Proposal proposal, RubricInput input, List<Criterion> originals, Row row) {
        var checked = verify(proposal, originals, row.str("answer"));
        var redactor = new RubricInput.Redactor(row);
        for (var item : checked.items()) {
            if (item.hit()) check(input.answer().substring(item.start(), item.end()).equals(item.quote()));
            check(redactor.mask(item.reason()).equals(item.reason()) && redactor.mask(item.suggestion()).equals(item.suggestion()));
        }
        return checked;
    }
}
