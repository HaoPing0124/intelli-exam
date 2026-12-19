package cn.intelliexam.ai.generation;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Row;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** R10 AI 溯源出题草稿生成、编辑与人工审核入库接口。 */
@RestController
@RequestMapping("/api/v1/ai/questions")
public class QuestionGenerationController {
    private final QuestionGenerationService service;

    public QuestionGenerationController(QuestionGenerationService service) {
        this.service = service;
    }

    @PostMapping("/generate")
    public Api<Row> generate(@RequestBody QuestionGenerationService.GenerateRequest body) {
        return Api.ok(service.generate(body));
    }

    @GetMapping("/drafts")
    public Api<List<Row>> drafts(@RequestParam long courseId,
                                 @RequestParam(required = false) String status) {
        return Api.ok(service.listDrafts(courseId, status));
    }

    @PutMapping("/drafts/{id}")
    public Api<Row> update(@PathVariable long id,
                           @RequestBody QuestionGenerationService.UpdateDraftRequest body) {
        return Api.ok(service.updateDraft(id, body));
    }

    public record ApproveBody(List<Long> pointIds) {}

    @PostMapping("/drafts/{id}/approve")
    public Api<Row> approve(@PathVariable long id, @RequestBody(required = false) ApproveBody body) {
        return Api.ok(service.approve(id, body == null ? List.of() : body.pointIds()));
    }

    @PostMapping("/drafts/{id}/reject")
    public Api<Void> reject(@PathVariable long id) {
        service.reject(id);
        return Api.done();
    }
}
