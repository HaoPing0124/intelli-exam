package cn.intelliexam.common;

/** 请求失败时，data 只放可公开的纠错信息，禁止直接返回异常对象。 */
public record Api<T>(String code, String message, T data, String traceId) {
    public static <T> Api<T> ok(T data) {
        return new Api<>("OK", "成功", data, TraceFilter.id());
    }

    public static Api<Void> done() {
        return ok(null);
    }

    public static Api<Object> error(Problem error) {
        return new Api<>(error.code(), error.getMessage(), error.details(), TraceFilter.id());
    }
}
