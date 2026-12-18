package cn.intelliexam.common;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(Problem.class)
    ResponseEntity<Api<Object>> handle(Problem e) {
        return ResponseEntity.status(e.status()).body(Api.error(e));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, ServletRequestBindingException.class,
        ConstraintViolationException.class, HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class, IllegalArgumentException.class, BindException.class})
    ResponseEntity<Api<Object>> invalid(Exception ex) {
        if (ex instanceof BindException b && b.getFieldError() != null) {
            return handle(Problem.bad("请检查字段 " + b.getFieldError().getField()));
        }
        return handle(Problem.bad("请检查参数类型、长度和必填项"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Api<Object>> large() { return handle(Problem.bad("文件超出上传限制")); }

    @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class})
    ResponseEntity<Api<Object>> missing() { return handle(Problem.missing()); }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Api<Object>> duplicate() { return handle(Problem.conflict("记录重复或关联数据已变更")); }

    @ExceptionHandler({TransientDataAccessException.class, DataAccessResourceFailureException.class})
    ResponseEntity<Api<Object>> database() { return handle(Problem.unavailable("数据服务繁忙，请稍后重试")); }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Api<Object>> other(Exception ex) {
        // JDBC 错误正文可能包含绑定值，日志仅记录异常类和代码位置。
        var frame = java.util.Arrays.stream(ex.getStackTrace())
            .filter(f -> f.getClassName().startsWith("cn.intelliexam.")).findFirst();
        LOG.error("请求失败 trace={} type={} at={}", TraceFilter.id(), ex.getClass().getSimpleName(), frame);
        return handle(new Problem(500, "INTERNAL_ERROR", "服务处理失败，请凭追踪号联系管理员"));
    }
}
