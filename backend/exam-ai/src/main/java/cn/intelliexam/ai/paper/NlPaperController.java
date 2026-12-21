package cn.intelliexam.ai.paper;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.common.Api;
import org.springframework.web.bind.annotation.*;

/** R11 自然语言组卷蓝图解析接口。仅产出可编辑蓝图提案，不直接写入试卷。 */
@RestController
@RequestMapping("/api/v1/ai/papers")
public class NlPaperController {
    private final NlPaperService service;

    public NlPaperController(NlPaperService service) {
        this.service = service;
    }

    @GetMapping("/status")
    public Api<ModelGateway.Route> status() {
        return Api.ok(service.status());
    }

    @PostMapping("/blueprint")
    public Api<NlPaperService.Proposal> blueprint(@RequestBody NlPaperService.ParseRequest body) {
        return Api.ok(service.parse(body));
    }
}
