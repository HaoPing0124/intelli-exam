package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/exams")
public class ExamController {
    private final ExamService service;
    public ExamController(ExamService service){this.service=service;}
    @PostMapping
    Api<Row> create(@RequestBody ExamPlan plan){return Api.ok(service.draft(null,plan));}
    @PutMapping("/{id}")
    Api<Row> update(@PathVariable long id,@RequestBody ExamPlan plan){return Api.ok(service.draft(id,plan));}
    @GetMapping
    Api<Page<Row>> list(@RequestParam(required=false) Long courseId,@RequestParam(defaultValue="1") int page,
                        @RequestParam(defaultValue="20") int size){return Api.ok(service.list(courseId,page,size));}
    @GetMapping("/{id}")
    Api<Row> detail(@PathVariable long id){return Api.ok(service.detail(id));}
    public record Change(Integer policyVersion,String reason){}
    @PostMapping("/{id}/publish")
    Api<Row> publish(@PathVariable long id,@RequestBody Change data){return Api.ok(service.publish(id,data.policyVersion()));}
    @PostMapping("/{id}/cancel")
    Api<Void> cancel(@PathVariable long id,@RequestBody Change data){
        service.cancel(id,data.policyVersion(),data.reason());return Api.done();
    }
    @GetMapping("/{id}/candidates")
    Api<Page<Row>> candidates(@PathVariable long id,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        return Api.ok(service.roster(id,q,page,size));
    }
    public record Eligibility(int version,Boolean enabled,String reason){}
    @PutMapping("/{id}/candidates/{candidate}")
    Api<Void> change(@PathVariable long id,@PathVariable long candidate,@RequestBody Eligibility data){
        Problem.require(data.enabled()!=null,"请明确资格状态");
        service.eligibility(id,candidate,data.version(),data.enabled(),data.reason());return Api.done();
    }
}
