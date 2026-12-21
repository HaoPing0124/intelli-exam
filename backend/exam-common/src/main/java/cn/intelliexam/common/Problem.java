package cn.intelliexam.common;

/** 业务拒绝仍使用异常，这样在事务内抛出时 Spring 会回滚已写入的数据。 */
public final class Problem extends RuntimeException {
    private final int status;
    private final String code;
    private final transient Object details;

    public Problem(int status, String code, String message, Object details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }

    public Problem(int status, String code, String message) {
        this(status, code, message, null);
    }

    public int status() { return status; }
    public String code() { return code; }
    public Object details() { return details; }

    public static Problem bad(String message) { return new Problem(400, "INVALID_INPUT", message); }
    public static Problem unauthenticated() { return new Problem(401, "UNAUTHENTICATED", "登录已失效，请重新登录"); }
    public static Problem denied() { return new Problem(403, "FORBIDDEN", "当前账号无权执行此操作"); }
    public static Problem missing() { return new Problem(404, "NOT_FOUND", "资源不存在或不可见"); }
    public static Problem conflict(String message) { return new Problem(409, "CONFLICT", message); }
    public static Problem unavailable(String message) { return new Problem(503, "UNAVAILABLE", message); }

    public static void require(boolean condition, String message) {
        if (!condition) throw bad(message);
    }
}
