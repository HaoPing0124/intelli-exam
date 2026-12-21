package cn.intelliexam.common;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;

/** 保持 SELECT 的显式列名顺序。长整型标识符在传到浏览器前转成字符串。 */
public final class Row extends LinkedHashMap<String, Object> {
    public String str(String key) { return get(key) == null ? null : get(key).toString(); }
    public long id(String key) { return Long.parseLong(str(key)); }
    public long id() { return id("id"); }
    public int num(String key) { return ((Number) get(key)).intValue(); }
    public boolean yes(String key) {
        return get(key) instanceof Boolean flag ? flag : get(key) instanceof Number n && n.intValue() != 0;
    }
    public Instant time(String key) { return (Instant) get(key); }
    public BigDecimal decimal(String key) { return new BigDecimal(str(key)); }
    public Row with(String key, Object value) {
        put(key, value);
        return this;
    }
}
