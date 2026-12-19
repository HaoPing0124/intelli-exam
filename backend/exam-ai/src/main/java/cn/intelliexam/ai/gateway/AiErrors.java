package cn.intelliexam.ai.gateway;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Problem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AiErrors {
    @ExceptionHandler(ModelGateway.Unavailable.class)
    ResponseEntity<Api<Object>> handle(ModelGateway.Unavailable ex) {
        String code = ex.getMessage() == null ? "AI_UNAVAILABLE" : ex.getMessage();
        int status = switch (code) {
            case "AI_INVALID_REQUEST" -> 400;
            case "AI_RATE_LIMIT", "AI_BUDGET" -> 429;
            default -> 503;
        };
        String message = switch (code) {
            case "AI_NOT_CONFIGURED" -> "未配置可用的 AI 模型服务，请先使用常规功能或联系管理员配置";
            case "AI_RATE_LIMIT" -> "AI 调用频率超限，请稍后重试";
            case "AI_BUDGET" -> "AI 预算额度已达上限，请联系管理员调整";
            case "AI_CIRCUIT_OPEN" -> "AI 供应商暂时熔断，请稍后重试";
            case "AI_TIMEOUT" -> "AI 响应超时，请稍后重试";
            case "AI_BUSY" -> "AI 服务当前并发已满，请稍后重试";
            case "AI_INVALID_REQUEST" -> "AI 请求参数无效";
            default -> "AI 服务暂不可用，请稍后重试或改用常规功能";
        };
        return ResponseEntity.status(status).body(Api.error(new Problem(status, code, message)));
    }
}
