package cn.intelliexam.ai.assistant;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.common.Api;
import cn.intelliexam.common.Problem;
import cn.intelliexam.security.Actor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.intelliexam.ai.gateway.ModelGateway.Data.INSTRUCTION;

/**
 * 全角色通用 AI 助手对话接口。
 * 复用统一 ModelGateway（自动读取 .env 中的 DeepSeek / OpenAI 兼容配置并计入用量与配额），
 * 所有实际业务写入仍由前端携带当前用户 JWT 调用受权限校验的 REST 接口执行。
 */
@RestController
@RequestMapping("/api/v1/ai/chat")
public class SmartChatController {

    public record ChatTurn(String role, String content) {}
    public record ChatRequest(
            @NotBlank @Size(max = 2000) String message,
            List<ChatTurn> history,
            @Size(max = 4000) String context
    ) {}
    public record ChatStatus(boolean available, String model, String role) {}
    public record ChatReply(String reply, String model, String traceId) {}

    private final ModelGateway gateway;

    public SmartChatController(ModelGateway gateway) {
        this.gateway = gateway;
    }

    @GetMapping("/status")
    public Api<ChatStatus> status() {
        Actor actor = Actor.current();
        try {
            var route = gateway.route(INSTRUCTION);
            return Api.ok(new ChatStatus(route.available(), route.model(), actor.kind()));
        } catch (ModelGateway.Unavailable e) {
            return Api.ok(new ChatStatus(false, "", actor.kind()));
        }
    }

    @PostMapping
    public Api<ChatReply> chat(@Valid @RequestBody ChatRequest req) {
        Actor actor = Actor.current();
        String role = actor.kind();

        StringBuilder sys = new StringBuilder();
        sys.append("你是智考云（IntelliExam）平台的 AI 智能助手。请用简洁、自然、直接的中文回答用户需求，不要说空话。\n");
        sys.append("当前登录用户角色：").append(role).append("。\n");
        sys.append("如果用户的需求涉及执行系统操作，请在回答末尾另起一行输出且仅输出一个 JSON 指令块（用 ```action 和 ``` 包裹），系统会自动执行该操作并反馈结果。\n");

        if ("TEACHER".equals(role)) {
            sys.append("""
                    教师端可执行的操作指令（按需选择）：
                    1. 创建课程: {"action":"course.create","name":"课程名称","description":"可选简介"}
                    2. 添加章节/知识点: {"action":"chapter.add","courseName":"所属课程名","names":["章节1","章节2"]}
                    3. 创建教学班: {"action":"class.create","courseName":"所属课程名","name":"班级名称"}
                    4. 创建题库: {"action":"bank.create","courseName":"所属课程名","name":"题库名称"}
                    5. 查看我的课程列表: {"action":"course.list"}
                    6. 跳转页面: {"action":"navigate","route":"/teach|/teach/banks|/teach/papers|/teach/exams|/teach/grading|/teach/results|/teach/ai"}
                    注意：如果用户说“创建一个新课程c语言”或类似建课需求，直接输出 course.create 指令即可，不要反问或拒绝。
                    """);
        } else if ("ADMIN".equals(role)) {
            sys.append("""
                    管理员端可执行的操作指令（按需选择）：
                    1. 创建账号: {"action":"user.create","role":"TEACHER|STUDENT|ADMIN","account":"登录账号","password":"至少10位密码","displayName":"显示姓名","studentNo":"学生学号可选"}
                    2. 查询账号列表: {"action":"user.list","q":"可选关键词"}
                    3. 跳转页面: {"action":"navigate","route":"/admin|/admin/users|/admin/courses|/admin/operations|/admin/ai|/admin/roles|/admin/logs|/admin/settings"}
                    注意：如果管理员要求创建课程，请说明管理员角色无建课权限，需先用教师账号登录建课，并可提供跳转账号管理或帮其直接创建教师账号。
                    """);
        } else {
            sys.append("""
                    学生端可执行的操作指令（按需选择）：
                    1. 加入教学班: {"action":"class.join","code":"邀请码"}
                    2. 跳转页面: {"action":"navigate","route":"/study|/study/courses|/study/results|/study/review|/study/report"}
                    """);
        }
        sys.append("如果用户只是提问、讨论教学方案、出题思路或咨询问题，直接给出高质量回答即可，无需输出 action 块。");

        StringBuilder userPrompt = new StringBuilder();
        if (req.context() != null && !req.context().isBlank()) {
            userPrompt.append("【当前页面与数据上下文】\n").append(req.context().strip()).append("\n\n");
        }
        if (req.history() != null && !req.history().isEmpty()) {
            int start = Math.max(0, req.history().size() - 6);
            userPrompt.append("【最近对话】\n");
            for (int i = start; i < req.history().size(); i++) {
                var turn = req.history().get(i);
                if (turn == null || turn.content() == null || turn.content().isBlank()) continue;
                String speaker = "user".equalsIgnoreCase(turn.role()) ? "用户" : "助手";
                String text = turn.content().length() > 500 ? turn.content().substring(0, 500) : turn.content();
                userPrompt.append(speaker).append("：").append(text).append("\n");
            }
            userPrompt.append("\n");
        }
        userPrompt.append("【当前消息】\n").append(req.message().strip());

        try {
            var reply = gateway.chat(
                    new ModelGateway.Request(actor.uid(), null, INSTRUCTION, "SMART_CHAT", "smart-chat-v1",
                            sys.toString(), userPrompt.toString()),
                    null
            );
            return Api.ok(new ChatReply(reply.text(), reply.model(), reply.traceId()));
        } catch (ModelGateway.Unavailable e) {
            throw Problem.bad("AI 模型暂不可用（" + e.getMessage() + "），请检查 .env 中的 API Key、模型名称与配额设置");
        }
    }
}
