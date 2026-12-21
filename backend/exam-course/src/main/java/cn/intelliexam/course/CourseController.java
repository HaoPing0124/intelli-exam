package cn.intelliexam.course;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CourseController {
    private final Db db;
    private final CourseService courses;
    private final CourseAccess access;
    private final RateLimits limits;
    public CourseController(Db db,CourseService courses,CourseAccess access,RateLimits limits){
        this.db=db;this.courses=courses;this.access=access;this.limits=limits;
    }

    @GetMapping("/courses")
    Api<Page<Row>> list(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size,
                       @RequestParam(defaultValue="") String q) {
        Actor a=Actor.current();
        String term="%"+q.strip()+"%";
        if(a.is("STUDENT")){
            return Api.ok(db.page("""
                select c.id,c.code,c.name,c.description,c.term,c.timezone,c.visibility,u.display_name as teacher,
                       group_concat(t.name order by t.id separator '、') as class_names
                from course c join sys_user u on u.id=c.created_by
                join course_class b on b.course_id=c.id and b.published=1
                join teaching_class t on t.id=b.class_id join class_member m on m.class_id=b.class_id
                where m.user_id=? and c.visibility='PUBLISHED' and c.name like ?
                group by c.id,u.id order by c.id desc
                """,page,size,a.uid(),term));
        }
        boolean manage=a.is("ADMIN");
        if(manage) Actor.require("course.inspect");
        else if(!a.is("TEACHER"))throw Problem.denied();
        return Api.ok(db.page("""
            select c.id,c.name,c.term,c.description,c.code,c.timezone,c.visibility,c.version,c.created_by,
                u.display_name as teacher,
                (select count(*) from course_class b where b.course_id=c.id) as class_count,
                (select count(distinct m.user_id) from course_class b join class_member m on m.class_id=b.class_id
                    where b.course_id=c.id) as student_count,
                (select count(*) from knowledge_point k where k.course_id=c.id) as point_count,
                (select count(*) from question_bank q where q.course_id=c.id) as bank_count
            from course c join sys_user u on u.id=c.created_by
            where (?=1 or exists(select 1 from course_teacher t where t.course_id=c.id and t.teacher_id=?))
            and c.visibility<>'ARCHIVED' and c.name like ? order by c.id desc
            """,page,size,manage,a.uid(),term));
    }

    @GetMapping("/courses/{id}")
    Api<Row> detail(@PathVariable long id) {
        if(Actor.current().is("STUDENT"))return Api.ok(access.student(id));
        var course=access.teacher(id);
        return Api.ok(course.with("teachers",db.list("""
            select u.id,u.display_name,u.account from course_teacher t join sys_user u on u.id=t.teacher_id
            where t.course_id=? order by u.id
            """,id)));
    }

    @GetMapping("/courses/defaults")
    Api<Row> defaults(){
        Actor.require("course.manage");
        return Api.ok(new Row().with("term",courses.config("term")).with("timezone",courses.config("timezone")));
    }

    @PostMapping("/courses")
    Api<Row> create(@RequestBody CourseService.Info data,@RequestParam(defaultValue="false") boolean separate) {
        return Api.ok(courses.create(data,separate));
    }
    @PutMapping("/courses/{id}")
    Api<Row> edit(@PathVariable long id,@RequestBody CourseService.Info data){return Api.ok(courses.update(id,data));}

    public record Collaborator(String account,Boolean remove){}
    public record Open(@NotEmpty List<@NotNull Long> classIds,@NotNull Integer version){}
    public record Name(@Positive long courseId,@NotBlank String name){}
    public record EditClass(String name,boolean inviteEnabled,Boolean rotate,Integer version){}
    public record Members(List<String> accounts,Boolean remove){}
    public record Invite(@NotBlank @Size(max=32) String code){}
    public record Knowledge(@Positive long courseId,@NotBlank String name,Long parentId,Integer sortNo,Integer version){}

    @PostMapping("/courses/{id}/teachers")
    Api<Void> teacher(@PathVariable long id,@RequestBody Collaborator data){
        courses.collaborate(id,data.account(),Boolean.TRUE.equals(data.remove()));return Api.done();
    }

    @PostMapping("/courses/{id}/publish")
    Api<Void> publish(@PathVariable long id,@RequestBody @Valid Open data){
        courses.publish(id,data.classIds(),data.version());return Api.done();
    }

    @GetMapping("/classes")
    Api<List<Row>> classes(@RequestParam long courseId){
        boolean admin=Actor.current().is("ADMIN");
        if(admin)Actor.require("course.inspect");
        else access.teacher(courseId);
        return Api.ok(db.list("""
            select t.id,t.course_id,t.name,t.version,b.published,
              if(? and t.course_id=b.course_id,t.invite_code,null) as invite_code,
              t.invite_enabled,(select count(*) from class_member where class_id=t.id) as member_count
            from course_class b join teaching_class t on b.class_id=t.id where b.course_id=? order by t.id
            """,!admin&&Actor.current().grants().contains("course.manage"),courseId));
    }

    @PostMapping("/classes")
    Api<Row> createClass(@Valid @RequestBody Name data){return Api.ok(courses.createClass(data.courseId(),data.name()));}

    @PostMapping("/courses/{courseId}/classes/{classId}")
    Api<Void> bind(@PathVariable long courseId,@PathVariable long classId){
        courses.bind(courseId,classId);return Api.done();
    }

    @PutMapping("/classes/{id}")
    Api<Row> editClass(@PathVariable long id,@RequestBody EditClass data){
        return Api.ok(courses.changeClass(id,data.name(),data.inviteEnabled(),Boolean.TRUE.equals(data.rotate()),data.version()));
    }

    @GetMapping("/classes/{id}/members")
    Api<Page<Row>> members(@PathVariable long id,@RequestParam(defaultValue="1") int page,
        @RequestParam(defaultValue="20") int size){
        Actor.require("course.manage");
        access.teacher(db.one("select course_id from teaching_class where id=?",id).id("courseId"));
        return Api.ok(db.page("""
            select u.id,u.account,u.display_name,u.student_no,m.joined_at from sys_user u
            join class_member m on u.id=m.user_id where m.class_id=? order by u.id
            """,page,size,id));
    }

    @PostMapping("/classes/{id}/members")
    Api<Void> members(@PathVariable long id,@RequestBody Members data){
        courses.roster(id,data.accounts(),Boolean.TRUE.equals(data.remove()));return Api.done();
    }

    @PostMapping("/classes/join")
    Api<String> join(@RequestBody @Valid Invite data){
        limits.check(String.valueOf(Actor.userId()),"join",10,60);
        return Api.ok(courses.join(data.code().strip()));
    }

    @GetMapping("/knowledge-points")
    Api<List<Row>> points(@RequestParam long courseId){
        if(Actor.current().is("STUDENT"))access.student(courseId);
        else access.teacher(courseId);
        return Api.ok(db.list("""
            select id,course_id,parent_id,name,sort_no,version from knowledge_point where course_id=? order by sort_no,id
            """,courseId));
    }

    @PostMapping("/knowledge-points")
    Api<Row> add(@RequestBody @Valid Knowledge data){
        return Api.ok(courses.point(data.courseId(),null,data.name(),data.parentId(),data.sortNo(),null));
    }

    @PutMapping("/knowledge-points/{id}")
    Api<Row> editPoint(@PathVariable long id,@RequestBody @Valid Knowledge data){
        return Api.ok(courses.point(data.courseId(),id,data.name(),data.parentId(),data.sortNo(),data.version()));
    }

    @GetMapping("/question-banks")
    Api<List<Row>> banks(@RequestParam long courseId){
        Actor.require("question.manage");
        access.teacher(courseId);
        return Api.ok(db.list("select id,course_id,name,version from question_bank where course_id=? order by id",courseId));
    }

    @PostMapping("/question-banks")
    Api<Row> bank(@RequestBody @Valid Name data){return Api.ok(courses.bank(data.courseId(),data.name()));}
}
