package cn.intelliexam.ai.assistant;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseService;
import cn.intelliexam.security.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {
    record AssistantMessage(@NotBlank @Size(max=1000) String text,
                   @NotNull @Pattern(regexp="(?!\\.{1,2}$)[A-Za-z0-9._:-]{1,64}") String clientMessageId,
                   @Positive Long pageCourseId) {}
    record AssistantChoice(String value,String label) {}
    record AssistantSelection(@NotBlank @Size(max=120) String choice) {}
    record AssistantPlan(List<String> steps,List<String> classes,int memberCount,String visibility,String notification,Instant expiresAt) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AssistantResource(String type, String id, String name, String term, String visibility) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AssistantSession(String id, boolean available, String term, AssistantResource current) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AssistantPrefill(String action, String courseId, String name, String description) {}
    record AssistantReceipt(String actionId,String status,String message,List<AssistantResource> resources,List<AssistantChoice> choices,
                   AssistantPlan plan,AssistantPrefill prefill,String traceId) {
        static AssistantReceipt note(String id,String status,String message){
            return new AssistantReceipt(id,status,message,List.of(),List.of(),null,null,TraceFilter.id());
        }
    }
    private final AssistantService service;
    private final CourseService courses;
    private final Db db;

    public AssistantController(AssistantService service,CourseService courses,Db db){
        this.service=service;this.courses=courses;this.db=db;
    }

    static Actor teacher(){
        var actor=Actor.require("assistant.write");
        if(!actor.is("TEACHER")) throw Problem.denied();
        Actor.require("ai.teach");
        return Actor.require("course.manage");
    }

    @PostMapping("/sessions")
    Api<AssistantSession> create(){
        var actor=teacher();
        String id=UUID.randomUUID().toString();
        var result=summary(id,null);
        db.update("insert into assistant_session(id,user_id) values(?,?)",id,actor.uid());
        return Api.ok(result);
    }

    private AssistantSession summary(String id, AssistantResource current){
        return new AssistantSession(id,service.available(),courses.config("term"),current);
    }

    @GetMapping("/sessions/{id}")
    Api<AssistantSession> resume(@PathVariable String id){
        // 恢复会话时只返回当前仍可见的最近课程。撤销协作不应泄露旧课程信息。
        Row session=db.one("""
            select s.id,c.id as course_id,c.name,c.term,c.visibility
            from assistant_session s
            left join course_teacher t on t.course_id=s.course_id and t.teacher_id=s.user_id
            left join course c on c.id=t.course_id and c.visibility<>'ARCHIVED'
            where s.id=? and s.user_id=?
            """,id,teacher().uid());
        var current=session.get("courseId")==null?null:new AssistantResource("course",
            session.str("courseId"),session.str("name"),session.str("term"),session.str("visibility"));
        return Api.ok(summary(session.str("id"),current));
    }

    @DeleteMapping("/sessions/{id}")
    Api<Void> clear(@PathVariable String id){
        if(db.update("delete from assistant_session where id=? and user_id=?",id,teacher().uid())!=1)
            throw Problem.missing();
        return Api.done();
    }

    @PostMapping("/sessions/{id}/messages")
    Api<AssistantReceipt> message(@PathVariable String id,@Valid @RequestBody AssistantMessage input){
        return Api.ok(service.send(id,input));
    }

    private String lookup(String id,String key){
        return db.one("select id from assistant_action where user_id=? and session_id=? and client_message_id=?",
            teacher().uid(),id,key).str("id");
    }

    @GetMapping("/sessions/{id}/messages/{key}")
    Api<AssistantReceipt> lookupMessage(@PathVariable String id,@PathVariable String key){return get(lookup(id,key));}

    @PostMapping("/sessions/{id}/messages/{key}/cancel")
    Api<AssistantReceipt> stop(@PathVariable String id,@PathVariable String key){return cancel(lookup(id,key));}

    @GetMapping("/actions/{id}")
    Api<AssistantReceipt> get(@PathVariable String id){return Api.ok(service.transition(id,"GET",null));}

    @PostMapping("/actions/{id}/confirm")
    Api<AssistantReceipt> confirm(@PathVariable String id,@RequestBody(required=false) Map<String,Object> body){
        teacher();
        Problem.require(body==null||body.isEmpty(),"确认不能修改计划");
        return Api.ok(service.transition(id,"CONFIRM",null));
    }

    @PostMapping("/actions/{id}/cancel")
    Api<AssistantReceipt> cancel(@PathVariable String id){return Api.ok(service.transition(id,"CANCEL",null));}

    @PostMapping("/actions/{id}/choose")
    Api<AssistantReceipt> choose(@PathVariable String id,@Valid @RequestBody AssistantSelection body){
        return Api.ok(service.transition(id,"CHOOSE",body.choice()));
    }
}
