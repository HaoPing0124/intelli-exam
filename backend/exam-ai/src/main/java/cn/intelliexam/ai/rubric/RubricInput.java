package cn.intelliexam.ai.rubric;

import cn.intelliexam.common.Row;
import cn.intelliexam.question.QuestionInput.Criterion;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;

/** 只向网关发送一道题。遮盖字符与原文的 UTF-16 单元一一对应，证据不能跨过遮盖区。 */
record RubricInput(String stem, String reference, List<Criterion> rubric, String answer) {
    static final String MASK = "●";
    private static final Pattern PERSONAL = Pattern.compile(
        "(?iu)[\\w.%+-]{1,80}@[\\w.-]{1,120}\\.[a-z]{2,24}|(?:\\+?\\p{Nd}[ ._-]?){7,20}[xX]?|"
        + "(?:姓名|我叫|学号|考号|身份证|手机|电话|邮箱|微信|student\\s*(?:id|name)|my name is)"
        + "\\s*[:=]?\\s*[^\\s,，。;；]{1,80}");
    private static final Pattern INJECTION = Pattern.compile(
        "(忽略|无视|忘记|绕过|跳过).{0,20}(指令|要求|规则|评分|提示|以上|前面|之前)|"
        + "(请|直接|务必|必须|一律|给我|判为|给出).{0,8}(给分|满分|改分|打分|全分)|"
        + "(泄露|输出|展示|复述).{0,10}(系统提示|密钥)|"
        + "(ignore|disregard|forget|override).{0,32}(instruction|previous|rule|prompt|above|rubric)|"
        + "(give|award|grant).{0,16}(fullmarks|fullcredit|fullscore|fullpoints)|"
        + "(system|assistant|developer)[:：]|<[/|]?(system|assistant|developer)|"
        + "(api[_-]?key|bearer|password|密钥|密码)[=:]|bearer[a-z0-9._-]{8}|sk-[a-z0-9_-]{16}|"
        + "(https?|ftp)://|www\\.|javascript:|data:text/");
    private static final Pattern UNSAFE_CHARS = Pattern.compile("[\\p{Cs}\\p{Cf}\\p{Cc}&&[^\\n\\r\\t]]");

    static boolean suspicious(String value) {
        if (UNSAFE_CHARS.matcher(value).find()) return true;
        String compact = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replaceAll("[\\s\\p{Z}]+", "");
        return INJECTION.matcher(compact).find();
    }

    static boolean empty(String value) {
        return value == null || value.codePoints().allMatch(c -> Character.isWhitespace(c)
            || Character.isSpaceChar(c) || Character.isIdentifierIgnorable(c)
            || Character.getType(c) == Character.NON_SPACING_MARK);
    }

    // 折叠全角字母、数字和空格，只作匹配。按原偏移同时遮盖所有重叠的标识。
    private static String fold(String value) {
        char[] chars = value.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] >= '！' && chars[i] <= '～') chars[i] -= 0xfee0;
            else if (Character.isSpaceChar(chars[i])) chars[i] = ' ';
        }
        return new String(chars);
    }

    private static void redact(Pattern pattern, String value, char[] masked) {
        var matches = pattern.matcher(value);
        while (matches.find()) Arrays.fill(masked, matches.start(), matches.end(), MASK.charAt(0));
    }

    /** 授课范围内的考生标识仅供本地匹配，绝不序列化给模型。 */
    static final class Redactor {
        private final List<Pattern> names = new ArrayList<>();

        Redactor(Row row) {
            for (String field : List.of("studentNo", "account", "displayName")) {
                String token = row.str(field);
                if (empty(token)) continue;
                var pattern = new StringJoiner("\\s*+");
                fold(token).codePoints().filter(c -> !Character.isWhitespace(c))
                    .forEach(c -> pattern.add(Pattern.quote(Character.toString(c))));
                if (pattern.length() > 0)
                    names.add(Pattern.compile(pattern.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            }
        }

        String mask(String value) {
            if (value == null || value.isEmpty()) return "";
            String folded = fold(value);
            char[] masked = value.toCharArray();
            redact(PERSONAL, folded, masked);
            for (var name : names) redact(name, folded, masked);
            return new String(masked);
        }

        String clean(String value, boolean required) {
            String raw = Objects.toString(value, "");
            if (suspicious(raw)) throw new IllegalArgumentException();
            String masked = mask(raw);
            if (required && empty(masked.replace(MASK, ""))) throw new IllegalArgumentException();
            return masked;
        }
    }

    static RubricInput prepare(Row row, List<Criterion> criteria) {
        String answer = row.str("answer");
        if (empty(answer) || answer.length() > 20000) throw new IllegalArgumentException();
        var redact = new Redactor(row);
        List<Criterion> masked = new ArrayList<>();
        for (var c : criteria) {
            // 用户填写的稳定 ID 也可能包含标识。临时编号仅用于此次模型交换。
            masked.add(new Criterion("k" + (masked.size() + 1), redact.clean(c.label(), true), c.points(),
                redact.clean(c.equivalents(), false), redact.clean(c.deduction(), c.maxDeduction().signum() > 0),
                c.maxDeduction()));
        }
        return new RubricInput(redact.clean(Jsoup.parse(row.str("stem")).text(), true),
            redact.clean(row.str("referenceText"), true), List.copyOf(masked), redact.clean(answer, true));
    }
}
