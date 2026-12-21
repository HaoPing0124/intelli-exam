package cn.intelliexam.ai.report;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Problem;
import cn.intelliexam.common.Row;
import org.springframework.web.bind.annotation.*;

/** R12 师生 AI 学情分析报告接口。 */
@RestController
@RequestMapping("/api/v1/ai/reports")
public class LearningReportController {
    private final LearningReportService service;

    public LearningReportController(LearningReportService service) {
        this.service = service;
    }

    @GetMapping("/status")
    public Api<Row> status() {
        return Api.ok(service.status());
    }

    public record TeacherReportRequest(Long examId, boolean refresh) {}
    public record StudentReportRequest(Long courseId, boolean refresh) {}

    @PostMapping("/teacher")
    public Api<Row> teacher(@RequestBody TeacherReportRequest body) {
        Problem.require(body != null && body.examId() != null, "请指定考试");
        return Api.ok(service.teacherReport(body.examId(), body.refresh()));
    }

    @PostMapping("/student")
    public Api<Row> student(@RequestBody StudentReportRequest body) {
        Problem.require(body != null && body.courseId() != null, "请指定课程");
        return Api.ok(service.studentReport(body.courseId(), body.refresh()));
    }
}
