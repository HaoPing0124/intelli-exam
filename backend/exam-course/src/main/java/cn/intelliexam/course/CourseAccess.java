package cn.intelliexam.course;

import cn.intelliexam.common.*;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Service;

@Service
public class CourseAccess {
    private final Db db;
    public CourseAccess(Db db) { this.db = db; }

    /** 其他模块先检查功能授权，再经此处验证授课关系。运维管理员不参与授课。 */
    public Row teacher(long courseId) { return teacher(courseId, Actor.current(), false); }
    public Row lock(long courseId) { return teacher(courseId, Actor.current(), true); }

    public Row teacher(long courseId, Actor actor, boolean lock) {
        if (!actor.is("TEACHER")) throw Problem.denied();
        return db.one("""
            select c.id,c.code,c.name,c.term,c.description,c.timezone,c.visibility,c.created_by,c.version
            from course c join course_teacher t on c.id=t.course_id
            where c.id=? and t.teacher_id=? and c.visibility<>'ARCHIVED'
            """ + (lock ? " for update" : ""), courseId,actor.uid());
    }

    public void owner(Row course) {
        if (course.id("createdBy")!=Actor.userId()) throw Problem.denied();
    }

    public void checkVersion(Row row,Integer expected) {
        if (expected==null || row.num("version")!=expected) throw Problem.conflict("资料已变更，请刷新后重新确认");
    }

    public Row student(long id) {
        if(!Actor.current().is("STUDENT"))throw Problem.denied();
        return db.one("""
            select id,name,term,description,timezone,code,visibility from course c
            where c.id=? and c.visibility='PUBLISHED' and exists (
              select 1 from course_class b join class_member m on b.class_id=m.class_id
              where b.course_id=c.id and b.published=1 and m.user_id=?)
            """,id,Actor.userId());
    }

    public void assertPoint(long courseId, long pointId) {
        if(db.count("select count(*) from knowledge_point where course_id=? and id=?",courseId,pointId)!=1)
            throw Problem.missing();
    }
}
