package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.paper.PaperReader;
import cn.intelliexam.security.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static cn.intelliexam.common.Problem.require;

@Service
public class ExamService {
    private final Db db;
    private final CourseAccess courses;
    private final ExamAccess access;
    private final PaperReader papers;
    private final Audit audit;
    private final ApplicationEventPublisher events;

    public ExamService(Db db,CourseAccess courses,ExamAccess access,PaperReader papers,Audit audit,ApplicationEventPublisher events){
        this.events=events;
        this.db=db;this.courses=courses;this.access=access;this.papers=papers;this.audit=audit;
    }
    @Transactional
    public Row draft(Long id,ExamPlan p){
        Actor.require("exam.manage");
        var course=courses.lock(p.courseId());
        var paper=papers.forPublication(p.courseId(),p.paperVersionId());
        p.validate(paper.decimal("total"));
        String fields="""
            course_id=?,paper_version_id=?,title=?,timezone=?,starts_at=?,ends_at=?,minutes=?,late_minutes=?,
            min_submit_minutes=?,pass_score=?,full_score=?,max_attempts=?,selection=?,shuffle_questions=?,shuffle_options=?,
            switch_policy=?,switch_limit=?,allow_force=?,scores_at=?,answers_at=?,instructions=?
            """;
        var params=new ArrayList<>(Arrays.<Object>asList(p.courseId(),p.paperVersionId(),p.title(),course.str("timezone"),
            p.startsAt(),p.endsAt(),p.minutes(),p.lateMinutes(),p.minSubmitMinutes(),p.passScore(),paper.decimal("total"),
            p.maxAttempts(),p.selection(),p.shuffleQuestions(),p.shuffleOptions(),p.switchPolicy(),p.switchLimit(),
            p.allowForce(),p.scoresAt(),p.answersAt(),p.instructions()));
        if(id==null){
            params.add(Actor.userId());
            id=db.insert("insert into exam set "+fields+",created_by=?",params.toArray());
        }else{
            var e=db.one("select * from exam where id=? and course_id=? for update",id,p.courseId());
            ExamAccess.version(e,p.policyVersion());
            if(!"DRAFT".equals(e.str("status")))throw Problem.conflict("只能编辑考试草稿");
            params.add(id);
            db.update("update exam set "+fields+",policy_version=policy_version+1 where id=?",params.toArray());
            db.update("delete from exam_class where exam_id=?",id);
        }
        for(long room:p.classIds()){
            int added=db.update("""
                insert into exam_class(exam_id,class_id,class_name)
                select ?,x.class_id,c.name from course_class x join teaching_class c on c.id=x.class_id
                where x.course_id=? and x.class_id=? and x.published=1
                """,id,p.courseId(),room);
            if(added!=1)throw Problem.bad("只能选择本课程已开放的班级");
        }
        audit.record("EXAM_DRAFT",id,"绑定试卷版本 "+p.paperVersionId());
        return db.one("select id,policy_version from exam where id=?",id);
    }

    @Transactional
    public Row publish(long id,Integer version){
        var e=access.teacher(id,"exam.manage",true);
        ExamAccess.version(e,version);
        if(!"DRAFT".equals(e.str("status")))throw Problem.conflict("考试已发布或已关闭");
        if(!db.now().isBefore(e.time("startsAt")))throw Problem.conflict("请将开考时间调整到未来");
        var paper=papers.forPublication(e.id("courseId"),e.id("paperVersionId"));
        require(paper.decimal("total").compareTo(e.decimal("fullScore"))==0,"卷面总分已变更");
        if(db.count("""
            select count(*) from exam_class x left join course_class b on x.class_id=b.class_id and b.course_id=? and b.published=1
            where x.exam_id=? and b.class_id is null
            """,e.id("courseId"),id)!=0)throw Problem.conflict("班级开放状态已改变");
        // 单个 SELECT 获取一致的名单快照，避免两次查询之间有人加入或退出。
        var rows=db.list("""
            select distinct u.id,u.display_name,u.account,u.student_no,x.class_id
            from exam_class x join class_member m on m.class_id=x.class_id
            join sys_user u on m.user_id=u.id and u.enabled=1
            join sys_user_role ur on ur.user_id=u.id join sys_role r on r.id=ur.role_id and r.kind='STUDENT'
            where x.exam_id=? order by u.id,x.class_id
            """,id);
        if(rows.isEmpty())throw Problem.conflict("班级内没有可参加考试的学生");
        Map<Long,Object[]> unique=new LinkedHashMap<>();
        for(var r:rows)unique.putIfAbsent(r.id(),new Object[]{id,r.id(),r.str("displayName"),r.str("account"),r.str("studentNo")});
        db.batch("insert into exam_candidate(exam_id,user_id,display_name,account,student_no) values(?,?,?,?,?)",
            new ArrayList<>(unique.values()));
        Map<Long,Long> candidates=new HashMap<>();
        for(var r:db.list("select id,user_id from exam_candidate where exam_id=?",id))candidates.put(r.id("userId"),r.id());
        db.batch("insert into exam_candidate_class(candidate_id,exam_id,class_id) values(?,?,?)",rows.stream()
            .map(r->new Object[]{candidates.get(r.id()),id,r.id("classId")}).toList());
        db.update("""
            update exam set status='SCHEDULED',published_at=utc_timestamp(3),candidate_count=?,policy_version=policy_version+1 where id=?
            """,unique.size(),id);
        access.notifyAllCandidates(id,"考试已发布",e.str("title")+"，请在我的考试查看时间及须知。");
        events.publishEvent(new PaperInvalidation.Changed(e.id("paperVersionId")));
        audit.record("EXAM_PUBLISH",id,"名单去重后 "+unique.size()+" 人");
        return new Row().with("id",String.valueOf(id)).with("candidateCount",unique.size()).with("policyVersion",version+1);
    }

    @Transactional
    public void cancel(long id,Integer version,String reason){
        var e=access.teacher(id,"exam.manage",true);
        ExamAccess.version(e,version);
        require(reason!=null&&!reason.isBlank()&&reason.length()<=300,"请填写取消原因，不超过 300 字");
        if(!ExamAccess.state(e,db.now()).equals("SCHEDULED"))throw Problem.conflict("只能取消未开始的考试");
        db.update("update exam set status='CANCELLED',cancelled_reason=?,policy_version=policy_version+1 where id=?",reason,id);
        access.notifyAllCandidates(id,"考试取消",e.str("title")+"，原因："+reason);
        events.publishEvent(new PaperInvalidation.Changed(e.id("paperVersionId")));
        audit.record("EXAM_CANCEL",id,reason);
    }

    @Transactional
    public void eligibility(long id,long candidate,int version,boolean enabled,String reason){
        var e=access.teacher(id,"exam.manage",true);
        require(reason!=null&&!reason.isBlank()&&reason.length()<=300,"请填写原因");
        if(!"SCHEDULED".equals(ExamAccess.state(e,db.now())))throw Problem.conflict("开考后不能变更固定名单");
        var row=db.one("select user_id,enabled,version from exam_candidate where exam_id=? and id=? for update",id,candidate);
        if(row.num("version")!=version||enabled==row.yes("enabled"))throw Problem.conflict("资格已变更");
        if(!enabled&&e.num("candidateCount")<=1)throw Problem.conflict("至少保留一位考生，可取消整场考试");
        db.update("update exam_candidate set enabled=?,version=version+1 where id=?",enabled,candidate);
        db.update("update exam set candidate_count=candidate_count+?,policy_version=policy_version+1 where id=?",enabled?1:-1,id);
        db.update("insert into notification(user_id,title,content) values(?,?,?)",row.id("userId"),
            enabled?"考试资格已恢复":"考试资格已撤销",e.str("title")+"，原因："+reason);
        audit.record("EXAM_ELIGIBILITY",candidate,(enabled?"恢复，":"撤销，")+reason);
    }

    public Page<Row> roster(long id,String q,int page,int size){
        access.teacher(id,"exam.manage",false);
        return db.page("""
            select c.id,c.display_name,c.account,c.student_no,c.enabled,c.status,c.attempts_used,c.version,
                   (select group_concat(x.class_name order by x.class_id separator '、') from exam_candidate_class b
                       join exam_class x on x.exam_id=b.exam_id and x.class_id=b.class_id where b.candidate_id=c.id) as classes
            from exam_candidate c where c.exam_id=? and (c.account like ? or c.display_name like ? or c.student_no=?)
            order by c.id
            """,page,size,id,"%"+q+"%","%"+q+"%",q);
    }

    // 学生仪表板限定返回列，避免夹带其他考生数据或卷库引用。
    private static final String PUBLIC="""
        select e.id,e.course_id,c.name as course_name,e.title,e.timezone,e.status,e.starts_at,e.ends_at,e.minutes,
            e.late_minutes,e.min_submit_minutes,e.pass_score,e.full_score,e.max_attempts,e.selection,e.shuffle_questions,
            e.shuffle_options,e.switch_policy,e.switch_limit,e.allow_force,e.scores_at,e.answers_at,e.instructions,e.policy_version,
            e.cancelled_reason,e.results_at,e.results_version,utc_timestamp(3) as server_time
        """;
    private static final String FROM=" from exam e join course c on c.id=e.course_id ";
    private static final String STUDENT=PUBLIC+",x.status as candidate_status,x.attempts_used"+FROM+
        "join exam_candidate x on x.exam_id=e.id where x.user_id=? and x.enabled=1 and e.status<>'DRAFT' ";
    private static final String TEACHER=PUBLIC+",e.paper_version_id,e.candidate_count,p.title as paper_title,p.version as paper_revision"+
        FROM+"join paper_version p on p.id=e.paper_version_id ";
    private Row decorate(Row row){
        return row.with("status",ExamAccess.state(row,row.time("serverTime")));
    }
    public Page<Row> list(Long course,int page,int size){
        Page<Row> rows;
        if(Actor.current().is("STUDENT")){
            Actor.require("exam.take");
            rows=course==null?db.page(STUDENT+" order by e.starts_at desc,e.id desc",page,size,Actor.userId()):
                db.page(STUDENT+" and e.course_id=? order by e.starts_at desc,e.id desc",page,size,Actor.userId(),course);
        }else{
            Actor.require("exam.manage");require(course!=null,"请选择课程");courses.teacher(course);
            rows=db.page(TEACHER+" where e.course_id=? order by e.id desc",page,size,course);
        }
        rows.items().forEach(this::decorate);
        return rows;
    }
    public Row detail(long id){
        if(Actor.current().is("STUDENT")){
            Actor.require("exam.take");
            return decorate(db.one(STUDENT+" and e.id=?",Actor.userId(),id));
        }
        access.teacher(id,"exam.manage",false);
        var row=db.one(TEACHER+" where e.id=?",id);
        row.put("classes",db.list("select class_id,class_name from exam_class where exam_id=? order by class_id",id));
        return decorate(row);
    }
}
