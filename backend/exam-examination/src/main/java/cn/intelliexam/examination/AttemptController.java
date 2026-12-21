package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AttemptController {
    private final Attempts service;
    public AttemptController(Attempts service){this.service=service;}
    @PostMapping("/exams/{id}/attempts")
    Api<Row> enter(@PathVariable long id,@RequestBody(required=false) Attempts.Enter body){
        return Api.ok(service.enter(id,body));
    }
    @GetMapping("/attempts/{id}")
    Api<Row> detail(@PathVariable long id){return Api.ok(service.detail(id));}
    @PutMapping("/attempts/{id}/answers/{itemId}")
    Api<Row> save(@PathVariable long id,@PathVariable long itemId,
                  @RequestHeader(value="X-Attempt-Generation",required=false) Integer generation,
                  @RequestBody AnswerBook.Change body){
        var result=service.save(id,itemId,generation,body);
        if(result.containsKey("receipt"))throw new Problem(409,"EXAM_EXPIRED","作答已收卷，未写入新答案",result);
        return Api.ok(result);
    }
    @PostMapping("/attempts/{id}/submit")
    Api<Row> submit(@PathVariable long id,@RequestHeader("Idempotency-Key") String key,
                    @RequestBody(required=false) Attempts.Submit body){
        return Api.ok(service.submit(id,key,body));
    }
    @PostMapping("/attempts/{id}/activity")
    Api<Row> activity(@PathVariable long id,@RequestBody Attempts.Activity body){
        return Api.ok(service.activity(id,body));
    }
    @PostMapping("/attempts/{id}/takeover")
    Api<Row> takeover(@PathVariable long id,@RequestBody Attempts.Takeover body){
        return Api.ok(service.takeover(id,body));
    }
}
