package cn.intelliexam.analysis;

import cn.intelliexam.common.*;
import cn.intelliexam.grading.Marking;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import static cn.intelliexam.common.Problem.require;

@Service
public class PracticeService {
    private final Db db;
    private final Json json;
    private final WrongLibrary library;
    public PracticeService(Db db,Json json,WrongLibrary library){this.db=db;this.json=json;this.library=library;}

    public record Answer(long itemId,int resultsVersion,String requestKey,List<String> selectedOptionIds,String freeText){}
    public record SelfRating(BigDecimal score){}

    @Transactional
    public Row submit(long id,Answer answer){
        var item=library.current(id,true);
        if(answer.itemId()!=item.id("itemId")||answer.resultsVersion()!=item.num("resultsVersion"))
            throw Problem.conflict("该题的评分依据已经变化，请刷新题目");
        require(answer.requestKey()!=null&&answer.requestKey().matches("[A-Za-z0-9_-]{1,100}"),"请提供有效的重练请求编号");
        var existing=db.find("select id,request_hash from practice_record where wrong_id=? and request_key=?",id,answer.requestKey());
        var hash=Crypto.digest(json.write(answer));
        if(existing.isPresent()){
            var saved=existing.get();
            if(!saved.str("requestHash").equals(hash))throw Problem.conflict("请求编号已被另一份重练记录占用");
            return result(item,saved.id());
        }
        var kind=item.str("kind");
        var options=answer.selectedOptionIds()==null?List.<String>of():answer.selectedOptionIds();
        String text=Objects.toString(answer.freeText(),"");
        require(text.length()<=20000,"作答最多 20000 字");
        if(kind.equals("SHORT")||kind.equals("FILL")){
            require(options.isEmpty()&&!text.isBlank(),"请输入重练内容");
        }else{
            require(text.isBlank()&&!options.isEmpty()&&(kind.equals("MULTIPLE")||options.size()==1),"请选择有效选项");
            var allowed=db.list("select option_id from question_option where question_version_id=?",item.id("questionVersionId"))
                .stream().map(o->o.str("optionId")).toList();
            require(options.stream().allMatch(Objects::nonNull)&&allowed.containsAll(options)
                &&new HashSet<>(options).size()==options.size(),"选项重复或不属于该题");
        }
        BigDecimal score=null;
        if(!kind.equals("SHORT")){
            var key=db.one("""
                select correct_json,partial_credit from attempt_question q join exam_key k on k.paper_question_id=q.paper_question_id
                where k.exam_id=? and q.id=?
                """,item.id("examId"),item.id("itemId"));
            score=Marking.score(kind,item.decimal("points"),json.strings(key.str("correctJson")),key.yes("partialCredit"),options,text);
        }
        long practice=db.insert("""
            insert into practice_record(wrong_id,exam_id,results_version,item_id,request_key,request_hash,
                                        selected_json,free_text,score,points) values(?,?,?,?,?,?,?,?,?,?)
            """,id,item.id("examId"),item.num("resultsVersion"),item.id("itemId"),answer.requestKey(),hash,
            json.write(options),text,score,item.decimal("points"));
        if(score!=null)schedule(item,score);
        return result(item,practice);
    }

    @Transactional
    public Row rate(long id,long record,SelfRating rating){
        var item=library.current(id,true);
        require("SHORT".equals(item.str("kind")),"只有简答重练支持自评");
        var saved=db.one("""
            select id,score,points from practice_record where id=? and wrong_id=? and item_id=? and results_version=? for update
            """,record,id,item.id("itemId"),item.num("resultsVersion"));
        Marking.manual(rating.score(),saved.decimal("points"));
        if(saved.get("score")==null){
            db.update("update practice_record set self_rated=1,score=? where id=?",rating.score(),record);
            schedule(item,rating.score());
        }else if(saved.decimal("score").compareTo(rating.score())!=0)throw Problem.conflict("该次重练已经自评");
        return result(item,record);
    }

    private void schedule(Row item,BigDecimal score){
        boolean perfect=score.compareTo(item.decimal("points"))==0;
        var next=ReviewSchedule.after(item.num("reviewStage"),perfect,db.now());
        db.update("""
            update wrong_question set review_stage=?,due_at=if(mastered and ?,null,?),mastered=mastered and ?,
                version=version+1 where id=?
            """,next.stage(),perfect,next.dueAt(),perfect,item.id());
    }
    private Row result(Row item,long record){
        var row=db.one("""
            select id,practiced_at,score,points,self_rated from practice_record where id=? and wrong_id=?
            """,record,item.id());
        return row.with("feedback",library.feedback(item)).with("progress",library.current(item.id(),false));
    }
}
