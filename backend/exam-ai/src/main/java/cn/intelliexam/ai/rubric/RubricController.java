package cn.intelliexam.ai.rubric;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Problem;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/grading/exams/{examId}")
public class RubricController {
    private final RubricService service;
    RubricController(RubricService service) { this.service = service; }

    public record RubricVersion(Integer version) {}
    public record RubricStatus(boolean available) {}

    @GetMapping("/rubric-status")
    Api<RubricStatus> rubricStatus(@PathVariable long examId) {
        return Api.ok(new RubricStatus(service.available(examId)));
    }

    @PostMapping("/items/{itemId}/rubric-advice")
    Api<RubricService.RubricAdvice> advise(@PathVariable long examId, @PathVariable long itemId,
                                     @RequestBody RubricVersion body) {
        Problem.require(examId > 0 && itemId > 0 && body.version() != null && body.version() > 0, "请提供有效的考试、卷题和阅卷版本");
        return Api.ok(service.advise(examId, itemId, body.version()));
    }

    @GetMapping("/rubric-priorities")
    Api<List<String>> priorities(@PathVariable long examId, @RequestParam List<Long> itemIds) {
        Problem.require(examId > 0 && !itemIds.isEmpty() && itemIds.size() <= 100
            && itemIds.stream().allMatch(id -> id != null && id > 0), "每次请选择 1 至 100 个有效卷题");
        return Api.ok(service.priorities(examId, itemIds));
    }
}
