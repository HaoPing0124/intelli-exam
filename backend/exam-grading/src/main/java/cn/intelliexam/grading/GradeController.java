package cn.intelliexam.grading;

import cn.intelliexam.common.*;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class GradeController {
    private final GradeReader reader;
    private final ResultsWorkflow workflow;
    private final ManualReview review;
    private final KeyCorrection correction;
    public GradeController(GradeReader reader,ResultsWorkflow workflow,ManualReview review,KeyCorrection correction){
        this.reader=reader;this.workflow=workflow;this.review=review;this.correction=correction;
    }
    @GetMapping("/grading")
    Api<Page<Row>> exams(@RequestParam long courseId,@RequestParam(defaultValue="1") int page,
                         @RequestParam(defaultValue="20") int size){
        return Api.ok(reader.exams(courseId,page,size));
    }
    @GetMapping("/grading/exams/{id}/attempts")
    Api<Page<Row>> attempts(@PathVariable long id,@RequestParam(defaultValue="false") boolean onlyPending,
        @RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page,
        @RequestParam(defaultValue="20") int size){
        return Api.ok(reader.attempts(id,onlyPending,q,page,size));
    }
    @GetMapping("/grading/exams/{id}/questions")
    Api<List<Row>> questions(@PathVariable long id){return Api.ok(reader.questions(id));}
    @GetMapping("/grading/exams/{id}/items")
    Api<Page<Row>> items(@PathVariable long id,@RequestParam(required=false) Long attemptId,
        @RequestParam(required=false) Long paperQuestionId,@RequestParam(defaultValue="false") boolean onlyPending,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        return Api.ok(reader.items(id,attemptId,paperQuestionId,onlyPending,page,size));
    }
    @GetMapping("/grading/exams/{id}/history/{itemId}")
    Api<List<Row>> history(@PathVariable long id,@PathVariable long itemId){return Api.ok(reader.history(id,itemId));}
    @PostMapping("/grading/{answerId}/preview")
    Api<Row> preview(@PathVariable long answerId,@RequestBody ManualReview.Input body){
        return Api.ok(review.process(answerId,body,true));
    }
    @PostMapping("/grading/{answerId}")
    Api<Row> sign(@PathVariable long answerId,@RequestBody ManualReview.Input body){
        return Api.ok(review.process(answerId,body,false));
    }
    @PostMapping("/grading/exams/{id}/corrections/{paperQuestionId}/preview")
    Api<Row> precheck(@PathVariable long id,@PathVariable long paperQuestionId,@RequestBody KeyCorrection.Input body){
        return Api.ok(correction.process(id,paperQuestionId,body,true));
    }
    @PostMapping("/grading/exams/{id}/corrections/{paperQuestionId}")
    Api<Row> correct(@PathVariable long id,@PathVariable long paperQuestionId,@RequestBody KeyCorrection.Input body){
        return Api.ok(correction.process(id,paperQuestionId,body,false));
    }
    public record Version(Integer resultsVersion){}
    @PostMapping("/exams/{id}/publish-scores")
    Api<Row> publish(@PathVariable long id,@RequestBody(required=false) Version body){
        return Api.ok(workflow.publish(id,body==null?null:body.resultsVersion()));
    }
    @PostMapping("/exams/{id}/archive")
    Api<Void> archive(@PathVariable long id,@RequestBody Version body){
        Problem.require(body.resultsVersion()!=null,"请指定成绩版本");
        workflow.archive(id,body.resultsVersion());return Api.done();
    }
    @GetMapping("/scores")
    Api<Page<Row>> scores(@RequestParam(required=false) Long courseId,@RequestParam(required=false) Long examId,
                          @RequestParam(defaultValue="1") int page,
                          @RequestParam(defaultValue="20") int size){
        return Api.ok(reader.scores(courseId,examId,page,size));
    }
    @GetMapping("/scores/{id}")
    Api<Row> detail(@PathVariable long id){return Api.ok(reader.score(id));}
}
