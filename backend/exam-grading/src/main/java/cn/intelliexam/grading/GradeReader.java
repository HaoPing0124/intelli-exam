package cn.intelliexam.grading;

import cn.intelliexam.common.*;
import cn.intelliexam.examination.ExamAccess;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.question.FileGrant;
import cn.intelliexam.security.Actor;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import static cn.intelliexam.common.Problem.require;

@Service
public class GradeReader implements FileGrant {
    private final Db db;
    private final ExamAccess access;
    private final CourseAccess courses;
    private final Json json;
    public GradeReader(Db db,ExamAccess access,CourseAccess courses,Json json){
        this.db=db;this.access=access;this.courses=courses;this.json=json;
    }

    public Page<Row> exams(long course,int page,int size){
        Actor.require("grading.manage");
        courses.teacher(course);
        return db.page("""
            select e.id,e.title,e.status,e.ends_at,e.candidate_count,e.full_score,e.pass_score,e.results_version,
                e.timezone,e.answers_at,e.scores_at,e.results_at,e.selection,
                (select count(*) from exam_attempt a where a.exam_id=e.id) as attempts,
                (select count(*) from exam_attempt a where a.exam_id=e.id and a.status='MANUAL') as manual,
                (select count(*) from exam_attempt a where a.exam_id=e.id and a.status='GRADED') as graded,
                (select count(*) from exam_candidate x where x.exam_id=e.id and x.status='ABSENT' and x.enabled=1) as absent
            from exam e where e.course_id=? and e.status not in ('DRAFT','CANCELLED')
            order by e.ends_at desc,e.id desc
            """,page,size,course);
    }
    private Row closed(long exam){
        var row=access.teacher(exam,"grading.manage",false);
        if(!ResultsWorkflow.CLOSED.contains(row.str("status")))throw Problem.conflict("收卷完成后可查看评分详情");
        return row;
    }
    public Page<Row> attempts(long exam,boolean onlyPending,String q,int page,int size){
        closed(exam);
        String clause=onlyPending?" and a.status='MANUAL' ":"";
        return db.page("""
            select a.id,a.status,a.attempt_no,a.submitted_at,c.account,c.display_name,c.student_no,s.total,
                (select count(*) from grading_record g where g.attempt_id=a.id and g.status='PENDING') as pending
            from exam_attempt a join exam_candidate c on c.id=a.candidate_id left join exam_score s on s.attempt_id=a.id
            where a.exam_id=? and (c.account like ? or c.display_name like ? or c.student_no=?)
            """+clause+" order by a.status='MANUAL' desc,c.id,a.attempt_no",page,size,exam,"%"+q+"%","%"+q+"%",q);
    }
    public List<Row> questions(long exam){
        var e=closed(exam);
        return db.list("""
            select p.id,p.sort_no,s.title as section_title,v.kind,v.stem,p.points,coalesce(n.pending,0) as pending,
                coalesce(n.graded,0) as graded
            from paper_question p join paper_section s on p.section_id=s.id
            join question_version v on p.question_version_id=v.id
            left join (select g.paper_question_id,sum(g.status='PENDING') as pending,sum(g.status='GRADED') as graded
                from grading_record g join exam_attempt a on a.id=g.attempt_id where a.exam_id=? group by g.paper_question_id) n
                on n.paper_question_id=p.id
            where p.paper_version_id=? order by s.sort_no,p.sort_no
            """,exam,e.id("paperVersionId"));
    }
    private static final String ITEM="""
        select g.item_id,g.attempt_id,g.paper_question_id,g.status,g.score,g.version,g.comment_text,
            iq.sort_no,iq.option_order_json,p.points,v.points as original_points,v.kind,v.stem,v.difficulty,
            p.question_version_id,v.rubric_json,v.reference_text,v.explanation,
            k.correct_json,k.partial_credit,k.correction_id,b.selected_json,b.free_text
        """;
    private static final String FROM="""
         from grading_record g join exam_attempt a on g.attempt_id=a.id
         join attempt_question iq on iq.id=g.item_id join paper_question p on g.paper_question_id=p.id
         join question_version v on p.question_version_id=v.id
         join exam_key k on k.exam_id=a.exam_id and k.paper_question_id=p.id
         left join exam_answer b on b.item_id=iq.id
        """;

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<Row> items(long exam,Long attemptId,Long paperQuestionId,boolean onlyPending,int page,int size){
        closed(exam);
        require((attemptId==null)!=(paperQuestionId==null),"按作答或按卷题选择一种阅卷方式");
        String where=attemptId!=null?" and a.id=? ":" and p.id=? ";
        if(onlyPending)where+=" and g.status='PENDING' ";
        var result=db.page(ITEM+",a.attempt_no,c.display_name,c.account,c.student_no "+FROM+
            " join exam_candidate c on c.id=a.candidate_id where a.exam_id=?"+where+"order by a.id,iq.sort_no",
            page,size,exam,attemptId==null?paperQuestionId:attemptId);
        enrich(result.items());
        return result;
    }

    /** 详细答案只在阅卷权限或本人答案开放策略通过后加载。恢复每份答卷的实际选项顺序。 */
    private void enrich(List<Row> rows){
        if(rows.isEmpty())return;
        Object[] ids=rows.stream().map(r->r.id("questionVersionId")).distinct().toArray();
        String in=" where question_version_id in ("+String.join(",",Collections.nCopies(ids.length,"?"))+")";
        var options=new HashMap<Long,Map<String,String>>();
        var images=new HashMap<Long,List<String>>();
        for(var o:db.list("select question_version_id,option_id,content from question_option"+in,ids))
            options.computeIfAbsent(o.id("questionVersionId"),k->new HashMap<>()).put(o.str("optionId"),o.str("content"));
        for(var f:db.list("select question_version_id,file_id from question_attachment"+in,ids))
            images.computeIfAbsent(f.id("questionVersionId"),k->new ArrayList<>()).add(f.str("fileId"));
        for(var r:rows){
            long version=r.id("questionVersionId");
            var map=options.getOrDefault(version,Map.of());
            var order=json.strings((String)r.remove("optionOrderJson"));
            r.put("options",order.stream().map(id->Map.of("id",id,"content",map.get(id))).toList());
            r.put("fileIds",images.getOrDefault(version,List.of()));
            r.put("selected",json.strings(Objects.toString(r.remove("selectedJson"),"[]")));
            r.put("freeText",Objects.toString(r.get("freeText"),""));
            r.put("correct",json.strings((String)r.remove("correctJson")));
            r.put("rubric",json.read((String)r.remove("rubricJson"),Object[].class));
            r.put("partialCredit",r.yes("partialCredit"));
            if(r.get("correctionId")!=null){
                // 原解析可能已失效，避免与更正后的答案冲突。原始版本与修改记录永久保留。
                r.put("explanation","");r.put("referenceText","");
            }
        }
    }
    public List<Row> history(long exam,long item){
        closed(exam);
        return db.list("""
            select h.version,h.old_score,h.new_score,h.reason,h.comment_text,h.correction_id,h.created_at,u.display_name,u.account
            from grading_history h join grading_record g on h.item_id=g.item_id
            join exam_attempt a on g.attempt_id=a.id join sys_user u on h.graded_by=u.id
            where a.exam_id=? and h.item_id=? order by h.version desc
            """,exam,item);
    }
    private static final String VISIBLE=Disclosure.VISIBLE;
    private static final String PERSONAL="""
        select s.attempt_id as id,s.total,s.version,e.id as exam_id,e.title,e.course_id,c.name as course_name,
            e.full_score,e.pass_score,e.selection,e.timezone,e.ends_at,e.results_at,e.results_version,
            e.answers_at,a.attempt_no,a.started_at,a.submitted_at,a.reason,
            if(e.answers_at<=utc_timestamp(3),1,0) as answers_visible,if(f.attempt_id=s.attempt_id,1,0) as final_result
        from exam_score s join exam e on s.exam_id=e.id join course c on c.id=e.course_id
        join exam_candidate x on s.candidate_id=x.id and x.enabled=1
        join exam_attempt a on s.attempt_id=a.id join final_score f on f.candidate_id=x.id
        where s.user_id=? and
        """+VISIBLE;
    public Page<Row> scores(Long course,Long exam,int page,int size){
        long uid=Actor.require("score.read").uid();
        String order=" order by e.ends_at desc,e.id desc,a.attempt_no desc";
        List<Object> args = new ArrayList<>();
        args.add(uid);
        String filters = "";
        if(course!=null){filters+=" and e.course_id=?";args.add(course);}
        if(exam!=null){filters+=" and e.id=?";args.add(exam);}
        return db.page(PERSONAL+filters+order,page,size,args.toArray());
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Row score(long attempt){
        long uid=Actor.require("score.read").uid();
        var s=db.one(PERSONAL+" and s.attempt_id=?",uid,attempt);
        if(s.yes("answersVisible")){
            boolean restricted=db.count("""
                select count(*) from exam_attempt a join attempt_question iq on iq.attempt_id=a.id
                join paper_question p on p.id=iq.paper_question_id where a.id=? and not (
                """+Disclosure.unshared("a.user_id","p.question_version_id")+")",attempt)>0;
            if(restricted)s.with("answersVisible",false).with("restricted",true);
            else{
                var rows=db.list(ITEM+FROM+" where a.id=? and a.user_id=? order by iq.sort_no",attempt,uid);
                enrich(rows);
                s.put("items",rows);
            }
        }
        return s;
    }
    @Override public boolean permits(Actor actor,long fileId){
        return actor.is("STUDENT")&&actor.grants().contains("score.read")&&db.count("""
            select exists(select 1 from exam_score s join exam e on s.exam_id=e.id
            join exam_candidate x on s.candidate_id=x.id and x.enabled=1
            join paper_question p on e.paper_version_id=p.paper_version_id
            join question_attachment f on f.question_version_id=p.question_version_id
            where s.user_id=? and f.file_id=? and e.answers_at<=utc_timestamp(3) and
            """+VISIBLE+" and "+Disclosure.unshared("s.user_id","p.question_version_id")+")",actor.uid(),fileId)==1;
    }
}
