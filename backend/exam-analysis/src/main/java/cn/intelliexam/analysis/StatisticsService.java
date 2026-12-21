package cn.intelliexam.analysis;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.examination.ExamAccess;
import cn.intelliexam.security.*;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import static cn.intelliexam.analysis.Metrics.*;
import static java.math.BigDecimal.valueOf;

@Service
public class StatisticsService {
    static final String VISIBLE=cn.intelliexam.grading.Disclosure.VISIBLE;
    private static final String CHOICES="('ENDED','GRADING','READY','PUBLISHED','ARCHIVED')";
    private static final String DURATION="greatest(0,timestampdiff(second,a.started_at,least(a.deadline_at,a.submitted_at)))";
    private static final String SCORES="""
        from exam_candidate c left join final_score f on f.exam_id=c.exam_id and f.candidate_id=c.id
        left join exam_attempt a on a.id=f.attempt_id
        where c.exam_id=? and c.enabled=1
        """;
    private final Db db;
    private final CourseAccess courses;
    private final ExamAccess access;
    private final Json json;
    private final Audit audit;
    public StatisticsService(Db db,CourseAccess courses,ExamAccess access,Json json,Audit audit){
        this.db=db;this.courses=courses;this.access=access;this.json=json;this.audit=audit;
    }

    public Page<Row> exams(long course,int page,int size){
        Actor.require("score.analyze");
        courses.teacher(course);
        return db.page("""
            select id,title,ends_at,status,results_version from exam where course_id=? and status in
            """+CHOICES+" order by ends_at desc,id desc",page,size,course);
    }
    private Row authorized(long id){
        var exam=access.teacher(id,"score.analyze",false);
        if(!Set.of("ENDED","GRADING","READY","PUBLISHED","ARCHIVED").contains(exam.str("status")))
            throw Problem.conflict("考试结束后才可分析成绩");
        return exam;
    }

    /** 汇总以授权时刻的同一份数据库快照计算。同一公布版本可复用，临时结果每次重查以免受异步积压影响。 */
    @Transactional(isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> report(long id){
        var e=authorized(id);
        int version=e.get("resultsAt")==null?0:e.num("resultsVersion");
        if(version>0){
            var cached=db.find("select content_json from exam_statistics where exam_id=? and results_version=? and content_json is not null",id,version);
            if(cached.isPresent())return json.object(cached.get().str("contentJson"));
        }
        Map<Long,Student> students=new LinkedHashMap<>();
        for(var r:db.list("select c.id,c.status,f.total,"+DURATION+" as seconds "+SCORES,id)){
            students.put(r.id(),new Student(r.get("total")==null?null:r.decimal("total"),"ABSENT".equals(r.str("status")),
                r.get("seconds")==null?0:r.id("seconds")));
        }
        var full=e.decimal("fullScore");
        var pass=e.decimal("passScore");
        var all=summary(List.copyOf(students.values()),full,pass);
        int group=groupSize(all);
        var report=new Row().with("examId",e.str("id")).with("title",e.str("title")).with("endsAt",e.time("endsAt"))
            .with("courseId",e.str("courseId")).with("resultsVersion",version).with("generatedAt",db.now())
            .with("fullScore",full).with("passScore",pass).with("selection",e.str("selection"))
            .with("summary",all).with("groupSize",group)
            .with("classrooms",classrooms(id,students,full,pass));
        addItems(report,id,e.id("paperVersionId"),all.participants(),group);
        // 并发首读时仅一位读取者落快照，保留先完成的相同版本结果。
        if(version>0){
            db.update("""
                update exam_statistics set content_json=?,computed_at=utc_timestamp(3)
                where exam_id=? and results_version=? and content_json is null
                """,json.write(report),id,version);
        }
        return report;
    }

    private List<Row> classrooms(long id,Map<Long,Student> students,BigDecimal full,BigDecimal pass){
        var rooms=db.list("select class_id,class_name from exam_class where exam_id=? order by class_id",id);
        Map<Long,List<Student>> members=new HashMap<>();
        for(var r:db.list("select candidate_id,class_id from exam_candidate_class where exam_id=?",id)){
            var s=students.get(r.id("candidateId"));
            if(s!=null)members.computeIfAbsent(r.id("classId"),k->new ArrayList<>()).add(s);
        }
        for(var room:rooms)room.put("summary",summary(members.getOrDefault(room.id("classId"),List.of()),full,pass));
        return rooms;
    }

    private void addItems(Row report,long exam,long paper,int count,int group){
        var items=db.list("""
            select p.id,p.points,s.title as section_title,p.sort_no,v.kind,left(v.stem,500) as stem
            from paper_question p join paper_section s on s.id=p.section_id join question_version v on v.id=p.question_version_id
            where p.paper_version_id=? order by s.sort_no,p.sort_no
            """,paper);
        Map<Long,Row> stats=new HashMap<>();
        if(count>0){
            // 明确在本场最终成绩内按总分降序、资格编号升序排位，计算高低组实得分。
            for(var r:db.list("""
                with ranked as (
                    select f.attempt_id,row_number() over(order by f.total desc,f.candidate_id) as rank_no
                    from final_score f where f.exam_id=?
                )
                select g.paper_question_id,sum(g.score) earned,sum(g.score=p.points) full_count,
                    sum(if(r.rank_no<=?,g.score,0)) top_sum,sum(if(r.rank_no>?,g.score,0)) bottom_sum
                from ranked r join grading_record g on g.attempt_id=r.attempt_id
                join paper_question p on g.paper_question_id=p.id group by g.paper_question_id
                """,exam,group,count-group))stats.put(r.id("paperQuestionId"),r);
        }
        Map<Long,List<Row>> tags=new LinkedHashMap<>();
        for(var r:db.list("""
            select p.id,k.point_id,k.point_path from paper_question p join question_knowledge k on k.question_version_id=p.question_version_id
            where p.paper_version_id=? order by p.id,k.point_id
            """,paper))tags.computeIfAbsent(r.id(),x->new ArrayList<>()).add(r);
        Map<String,Bucket> kinds=new LinkedHashMap<>(),points=new LinkedHashMap<>();
        Map<String,String> labels=new HashMap<>();
        for(var item:items){
            var r=stats.get(item.id());
            var max=item.decimal("points");
            var earned=r==null?BigDecimal.ZERO:r.decimal("earned");
            int fullCount=r==null?0:r.num("fullCount");
            var discrimination=r==null?null:discrimination(r.decimal("topSum"),r.decimal("bottomSum"),group,max);
            item.with("stem",Jsoup.parse(item.str("stem")).text()).with("fullCount",fullCount)
                .with("fullRate",percent(valueOf(fullCount),valueOf(count))).with("earned",earned)
                .with("rate",percent(earned,max.multiply(valueOf(count)))).with("discrimination",discrimination);
            kinds.computeIfAbsent(item.str("kind"),k->new Bucket()).add(earned,max,count);
            for(var tag:tags.getOrDefault(item.id(),List.of())){
                labels.putIfAbsent(tag.str("pointId"),tag.str("pointPath"));
                points.computeIfAbsent(tag.str("pointId"),k->new Bucket()).add(earned,max,count);
            }
        }
        report.with("items",items)
            .with("kinds",kinds.entrySet().stream().map(x->x.getValue().rate(x.getKey(),x.getKey())).toList())
            .with("knowledge",points.entrySet().stream().map(x->x.getValue().rate(x.getKey(),labels.get(x.getKey()))).toList());
    }

    private static final String DETAIL="""
        select c.id,c.account,c.student_no,c.display_name,c.status,c.attempts_used,f.total,a.attempt_no,
        (select group_concat(x.class_name order by x.class_id separator '、') from exam_candidate_class b
          join exam_class x on x.exam_id=b.exam_id and x.class_id=b.class_id where b.candidate_id=c.id) as classes,
        """+DURATION+" as seconds "+SCORES;
    public Page<Row> roster(long id,String search,int page,int size){
        authorized(id);
        return db.page(DETAIL+" and (c.account like ? or c.display_name like ? or c.student_no=?) order by c.id",
            page,size,id,"%"+search+"%","%"+search+"%",search);
    }

    @Transactional(isolation=Isolation.REPEATABLE_READ)
    public byte[] export(long id){
        var exam=authorized(id);
        List<List<String>> data=new ArrayList<>();
        String version=exam.get("resultsAt")==null?"临时统计":"第 "+exam.num("resultsVersion")+" 版";
        for(var r:db.list(DETAIL+" order by c.id",id)){
            boolean valid=r.get("total")!=null;
            String outcome=valid?r.decimal("total").compareTo(exam.decimal("passScore"))>=0?"及格":"未及格":
                "ABSENT".equals(r.str("status"))?"缺考":"待结算";
            data.add(List.of(exam.str("title"),version,r.str("account"),Objects.toString(r.get("studentNo"),""),
                r.str("displayName"),Objects.toString(r.get("classes"),""),Objects.toString(r.get("total"),""),
                exam.str("fullScore"),exam.str("passScore"),outcome,
                "LAST".equals(exam.str("selection"))?"末次":"最高",Objects.toString(r.get("attemptNo"),""),
                Objects.toString(r.get("seconds"),"")));
        }
        byte[] bytes=cn.intelliexam.question.WorkbookIO.write("成绩",List.of("考试","公布版本","账号","学号","姓名","教学班",
            "最终分数","满分","及格线","结果","取分规则","有效作答序号","作答秒数"),data);
        audit.record("SCORES_EXPORT",id,version+"，共 "+data.size()+" 名考生");
        return bytes;
    }

    /** 学生成绩趋势只输出本人成绩和满分，绝不携带题项、班级排名或标准答案。 */
    public Page<Row> mine(Long course,int page,int size){
        long uid=Actor.require("score.read").uid();
        String sql="""
            select e.id,e.course_id,c.name as course_name,e.title,e.ends_at,e.full_score,e.pass_score,
                e.results_version,f.total,round(f.total*100/e.full_score,2) as rate
            from final_score f join exam e on e.id=f.exam_id join course c on c.id=e.course_id
            where f.user_id=? and
            """+VISIBLE;
        String order=" order by e.ends_at desc,e.id desc";
        return course==null?db.page(sql+order,page,size,uid):db.page(sql+" and e.course_id=?"+order,page,size,uid,course);
    }
}
