package cn.intelliexam.analysis;

import cn.intelliexam.common.*;
import cn.intelliexam.question.FileGrant;
import cn.intelliexam.question.QuestionInput;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static cn.intelliexam.common.Problem.require;

@Service
public class WrongLibrary implements FileGrant {
    private final Db db;
    private final Json json;
    public WrongLibrary(Db db,Json json){this.db=db;this.json=json;}

    // 不对保密题目给出“错了哪道题”的提示，特别是判断题，以免仅凭失分记录反推出答案。
    private static final String OPEN="""
        from wrong_question w join wrong_source x on x.wrong_id=w.id
        join exam e on x.exam_id=e.id and x.results_version=e.results_version
        join question_version v on v.id=w.question_version_id
        join course c on c.id=w.course_id
        where w.user_id=? and e.answers_at<=utc_timestamp(3) and
        """+StatisticsService.VISIBLE+" and "+cn.intelliexam.grading.Disclosure.unshared("w.user_id","w.question_version_id");
    private static final String FIELDS="""
        select w.id,w.question_version_id,w.course_id,c.name as course_name,w.note,w.mastered,w.version,
            w.review_stage,w.due_at,(w.due_at<=utc_timestamp(3)) as due,
            v.kind,v.stem,v.difficulty,x.exam_id,x.item_id,x.results_version,x.score,x.points,
            e.title as exam_title,e.ends_at
        """;
    private static final String LATEST=" order by e.ends_at desc,e.id desc limit 1";

    public Row filters(){
        long uid=Actor.require("wrong.review").uid();
        var courses=db.list("select distinct w.course_id,c.name "+OPEN+" order by c.name,w.course_id",uid);
        var points=db.list("""
            select distinct source.course_id,k.point_id,k.point_path from (select distinct w.course_id,w.question_version_id
            """+OPEN+"""
            ) source join question_knowledge k on k.question_version_id=source.question_version_id
            order by k.point_path
            """,uid);
        var totals=db.one("""
            select count(*) as total,coalesce(sum(mastered),0) as mastered,
              coalesce(sum(if(due_at<=utc_timestamp(3),1,0)),0) as due from (
              select distinct w.id,w.mastered,w.due_at
            """+OPEN+") source",uid);
        return totals.with("courses",courses).with("points",points);
    }

    public Page<Row> list(Long course,Long point,String state,int page,int size){
        List<Object> args=new ArrayList<>();args.add(Actor.require("wrong.review").uid());
        String sql=FIELDS+",row_number() over(partition by w.id order by e.ends_at desc,e.id desc) as position_no,"+
            "count(*) over(partition by w.id) as occurrences "+OPEN;
        if(course!=null){sql+=" and w.course_id=?";args.add(course);}
        if(point!=null){
            sql+=" and exists(select 1 from question_knowledge k where k.question_version_id=w.question_version_id and k.point_id=?)";
            args.add(point);
        }
        sql+=switch(state){
            case "DUE"->" and w.mastered=0 and w.due_at<=utc_timestamp(3)";
            case "ACTIVE"->" and w.mastered=0";
            case "MASTERED"->" and w.mastered=1";
            case "ALL"->"";
            default->throw Problem.bad("未知复习状态");
        };
        return db.page("select * from ("+sql+") source where position_no=1 order by mastered,due_at,id desc",page,size,args.toArray());
    }

    Row current(long id,boolean lock){
        long uid=Actor.require("wrong.review").uid();
        if(lock)db.one("select id from wrong_question where id=? and user_id=? for update",id,uid);
        return db.one(FIELDS+OPEN+" and w.id=?"+LATEST,uid,id);
    }

    private Row details(Row item){
        long version=item.id("questionVersionId");
        var tags=db.list("select point_id,point_path from question_knowledge where question_version_id=? order by point_id",version);
        var choices=db.list("select option_id as id,content from question_option where question_version_id=? order by sort_no",version);
        var files=db.list("select file_id from question_attachment where question_version_id=? order by file_id",version);
        var history=db.list("""
            select id,practiced_at,score,points,self_rated from practice_record where wrong_id=? order by id desc limit 10
            """,item.id());
        return item.with("tags",tags).with("options",choices)
            .with("fileIds",files.stream().map(f->f.str("fileId")).toList()).with("history",history);
    }

    public Row detail(long id){return details(current(id,false));}

    /** 优先推荐同知识点、同题型的另一道经审核题目，只在本人已开放的错题来源中选题。 */
    public Row variant(long id){
        var origin=current(id,false);
        long uid=Actor.userId();
        var target=db.find(FIELDS+OPEN+"""
            and w.id<>? and w.course_id=? and v.kind=? and v.review_status='APPROVED'
            and exists(select 1 from question_knowledge k join question_knowledge original on k.point_id=original.point_id
                where k.question_version_id=v.id and original.question_version_id=?)
            order by w.mastered,w.due_at,w.id,e.ends_at desc,e.id desc limit 1
            """,uid,id,origin.id("courseId"),origin.str("kind"),origin.id("questionVersionId"))
            .orElseThrow(()->new Problem(404,"NO_VARIANT","暂无其他已开放且同题型、同知识点的错题"));
        return details(target);
    }

    public Row explanation(long id){return feedback(current(id,false));}
    Row feedback(Row item){
        // 使用当前考试有效更正，避免更正后仍按原始答案判练习或展示冲突解析。
        var r=db.one("""
            select k.correct_json,k.partial_credit,k.correction_id,v.explanation,v.reference_text,v.rubric_json,
                a.free_text,a.selected_json,g.comment_text
            from attempt_question q join exam_key k on k.exam_id=? and k.paper_question_id=q.paper_question_id
            join question_version v on v.id=k.question_version_id
            join grading_record g on g.item_id=q.id left join exam_answer a on a.item_id=q.id where q.id=?
            """,item.id("examId"),item.id("itemId"));
        r.put("correct",json.strings((String)r.remove("correctJson")));
        r.put("originalSelected",json.strings(Objects.toString(r.remove("selectedJson"),"[]")));
        r.put("rubric",json.read((String)r.remove("rubricJson"),QuestionInput.Criterion[].class));
        if(r.get("correctionId")!=null){
            r.with("explanation","本题已由任课教师勘误，以本场更正后的答案为准。").with("referenceText","");
        }
        return r;
    }

    public record Edit(int version,String note,Boolean mastered){}
    @Transactional
    public Row edit(long id,Edit edit){
        var item=current(id,true);
        require(edit.note()!=null&&edit.note().length()<=4000&&edit.mastered()!=null,"请提交笔记和掌握状态，笔记不超过 4000 字");
        if(item.num("version")!=edit.version())throw Problem.conflict("错题笔记或复习进度有变化，请刷新后重试");
        db.update("""
            update wrong_question set note=?,mastered=?,due_at=if(?,null,coalesce(due_at,utc_timestamp(3))),
              review_stage=if(?,0,review_stage),version=version+1 where id=?
            """,edit.note(),edit.mastered(),edit.mastered(),edit.mastered(),id);
        return current(id,false);
    }

    @Override public boolean permits(Actor actor,long fileId){
        return actor.grants().contains("wrong.review")&&db.count("select exists(select 1 "+OPEN+"""
            and exists(select 1 from question_attachment f where f.question_version_id=w.question_version_id and f.file_id=?))
            """,actor.uid(),fileId)==1;
    }
}
