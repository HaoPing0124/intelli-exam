package cn.intelliexam.analysis;

import cn.intelliexam.common.*;
import cn.intelliexam.question.ImportController;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class StatisticsController {
    private final StatisticsService service;
    public StatisticsController(StatisticsService service){this.service=service;}

    @GetMapping("/statistics/exams")
    Api<Page<Row>> exams(@RequestParam long courseId,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        return Api.ok(service.exams(courseId,page,size));
    }
    @GetMapping("/statistics")
    Api<Map<String,Object>> report(@RequestParam long examId){return Api.ok(service.report(examId));}

    @GetMapping("/statistics/roster")
    Api<Page<Row>> roster(@RequestParam long examId,@RequestParam(defaultValue="") String q,
                         @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        return Api.ok(service.roster(examId,q,page,size));
    }
    @GetMapping("/scores/export")
    ResponseEntity<byte[]> export(@RequestParam long examId){return ImportController.download("scores-"+examId,service.export(examId));}

    @GetMapping("/statistics/mine")
    Api<Page<Row>> mine(@RequestParam(required=false) Long courseId,@RequestParam(defaultValue="1") int page,
                        @RequestParam(defaultValue="20") int size){
        return Api.ok(service.mine(courseId,page,size));
    }
}
