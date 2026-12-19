package cn.intelliexam.ai.gateway;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 统一模型网关（R20）。
 * 调用方在请求前和结果落地前校验业务权限，结构化输出仍须做字段和语义校验，禁止模型直接写库。
 *
 * 预留扩展点：
 * - Data.INSTRUCTION 同时供 R11（自然语言组卷）与后续预留的 R14（页面内操作助手）复用；
 * - Data.ANONYMOUS_ANSWER 预留给后续 R19（Rubric 辅助阅卷）使用，当前不接通评分写库路径。
 */
public interface ModelGateway {
    enum Data { INSTRUCTION, MATERIAL, STATISTICS, ANONYMOUS_ANSWER }

    /** 仅内部构造。无课程上下文时 courseId 为空，操作者来自登录态。 */
    record Request(long actorId, Long courseId, Data data, String task, String template,
                   String system, String input) {}

    /** available 仅表示存在匹配配置，运行中仍可能限流或失败。 */
    record Route(boolean available, String model, String configDigest) {}
    record Reply(String text, String model, String traceId) {}
    record Vector(double[] values, String model, String traceId) {}

    /** 脱敏后的供应商状态摘要（不含密钥），供管理端展示。 */
    record ProviderStatus(String id, String model, Set<String> capabilities, Set<String> allowedData,
                          String policy, String priceVersion, BigDecimal dailyBudget,
                          int timeoutMs, int concurrency, int maxTokens, String circuitState) {}

    Route route(Data data);
    Route embedRoute(Data data);
    Reply structured(Request request);
    Reply chat(Request request, Consumer<String> draft);
    Vector embed(Request request);
    List<ProviderStatus> providerStatuses();

    /** code 为固定短码，禁止附带供应商响应、提示词或密钥。 */
    class Unavailable extends RuntimeException {
        public Unavailable(String code) { super(code); }
    }
}
