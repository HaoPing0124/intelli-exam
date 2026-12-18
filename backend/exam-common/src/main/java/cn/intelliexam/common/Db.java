package cn.intelliexam.common;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Repository
public class Db {
    private static final Pattern UNDERSCORE = Pattern.compile("_([a-z])");
    private static final RowMapper<Row> MAPPER = (rs, index) -> {
        var meta = rs.getMetaData();
        var row = new Row();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            String name = UNDERSCORE.matcher(meta.getColumnLabel(i)).replaceAll(m -> m.group(1).toUpperCase());
            Object value = rs.getObject(i);
            if (value instanceof Long && (name.equals("id") || name.endsWith("Id") || name.endsWith("By"))) {
                value = value.toString();
            } else if (value instanceof Timestamp t) value = t.toInstant();
            else if (value instanceof LocalDateTime d) value = d.toInstant(ZoneOffset.UTC);
            row.put(name, value);
        }
        return row;
    };

    private final JdbcTemplate jdbc;
    public Db(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static Object[] bind(Object[] args) {
        return Arrays.stream(args).map(x -> x instanceof Instant i ? Timestamp.from(i) : x).toArray();
    }

    public List<Row> list(String sql, Object... args) { return jdbc.query(sql, MAPPER, bind(args)); }

    public Optional<Row> find(String sql, Object... args) {
        var rows = list(sql, args);
        if (rows.size() > 1) throw new IllegalStateException("单行查询返回多行");
        return rows.stream().findFirst();
    }

    public Row one(String sql, Object... args) { return find(sql, args).orElseThrow(Problem::missing); }

    public long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, bind(args));
        return value == null ? 0L : value;
    }

    /** sql 必须由代码提供，筛选参数全部经占位符绑定。 */
    public Page<Row> page(String sql, int page, int size, Object... args) {
        int offset = Page.offset(page, size);
        long n = count("select count(*) from (" + sql + ") page_source", args);
        Object[] params = Arrays.copyOf(args, args.length + 2);
        params[args.length] = size;
        params[args.length + 1] = offset;
        return new Page<>(list(sql + " limit ? offset ?", params), n, page, size);
    }

    public int update(String sql, Object... args) { return jdbc.update(sql, bind(args)); }

    public void batch(String sql, List<Object[]> rows) {
        if (!rows.isEmpty()) jdbc.batchUpdate(sql, rows.stream().map(Db::bind).toList());
    }

    public long insert(String sql, Object... args) {
        var keys = new GeneratedKeyHolder();
        Object[] values = bind(args);
        jdbc.update(con -> {
            var stmt = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < values.length; i++) stmt.setObject(i + 1, values[i]);
            return stmt;
        }, keys);
        return java.util.Objects.requireNonNull(keys.getKey()).longValue();
    }

    // 在获得行锁后单独查询，避免使用开始等待锁之前的时间判定截止。
    public Instant now() { return one("select utc_timestamp(3) as tick").time("tick"); }
}
