package cn.intelliexam.question;

import cn.intelliexam.common.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/questions")
public class QuestionController {
    private final QuestionService service;
    private final Db db;
    public QuestionController(QuestionService service,Db db){this.service=service;this.db=db;}

    @GetMapping
    Api<Page<Row>> list(@RequestParam long bankId,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="") String kind,@RequestParam(defaultValue="") String difficulty,
        @RequestParam(defaultValue="") String status,@RequestParam(required=false) Long pointId,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size){
        service.authorize(bankId);
        List<Object> params=new ArrayList<>();
        params.add(bankId);
        StringBuilder sql=new StringBuilder("""
            select q.id,q.external_no,q.exposure,v.id as version_id,v.version,v.stem,v.kind,v.difficulty,v.points,
                v.review_status,v.created_at from question q
                join question_version v on q.id=v.question_id and v.version=q.latest_version
                where q.bank_id=? and q.archived=0
            """);
        if(!q.isBlank()){sql.append(" and (v.stem like ? or q.external_no=?)");params.add("%"+q+"%");params.add(q);}
        if(!kind.isBlank()){sql.append(" and v.kind=?");params.add(kind);}
        if(!difficulty.isBlank()){sql.append(" and v.difficulty=?");params.add(difficulty);}
        if(!status.isBlank()){sql.append(" and v.review_status=?");params.add(status);}
        if(pointId!=null){
            sql.append(" and exists(select 1 from question_knowledge t where t.question_version_id=v.id and t.point_id=?)");
            params.add(pointId);
        }
        return Api.ok(db.page(sql+" order by q.id desc",page,size,params.toArray()));
    }

    @PostMapping
    Api<Row> create(@RequestBody QuestionInput body){return Api.ok(service.save(null,body));}

    @PutMapping("/{id}")
    Api<Row> edit(@PathVariable long id,@RequestBody QuestionInput body){return Api.ok(service.save(id,body));}

    @GetMapping("/{id}")
    Api<Row> detail(@PathVariable long id,@RequestParam(required=false) Integer version){
        return Api.ok(service.detail(id,version));
    }

    @GetMapping("/{id}/versions")
    Api<List<Row>> history(@PathVariable long id){
        service.header(id);
        return Api.ok(db.list("""
            select id,version,created_at,created_by,review_status,review_note,reviewed_at,reviewed_by
            from question_version where question_id=? order by version desc
            """,id));
    }

    public record Review(@Positive long versionId,@NotNull Boolean approve,String note){}
    @PostMapping("/{id}/review")
    Api<Void> review(@PathVariable long id,@RequestBody @Valid Review data){
        service.review(id,data.versionId(),data.approve(),data.note());return Api.done();
    }

    @PostMapping("/{id}/archive")
    Api<Void> archive(@PathVariable long id){service.archive(id);return Api.done();}
}
