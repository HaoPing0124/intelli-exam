package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.security.Actor;
import cn.intelliexam.course.CourseAccess;
import org.springframework.stereotype.Service;

@Service
public class ExamAccess {
    private final Db db;
    private final CourseAccess access;
    public ExamAccess(Db db,CourseAccess access){this.db=db;this.access=access;}
    public Row teacher(long id,String grant,boolean lock){
        Actor.require(grant);
        long course=db.one("select course_id from exam where id=?",id).id("courseId");
        if(lock)access.lock(course);else access.teacher(course);
        return db.one("select * from exam where id=?"+(lock?" for update":""),id);
    }
    /** 普通作答对策略用共享锁，场次加时用排他锁。二者都要先锁策略、再锁个人记录。 */
    public Row shared(long id){
        return db.one("select * from exam where id=? for share",id);
    }
    public static String state(Row e,java.time.Instant now){
        return ExamClock.status(e.str("status"),e.time("startsAt"),e.time("endsAt"),now);
    }
    public static void version(Row e,Integer expected){
        if(!Integer.valueOf(e.num("policyVersion")).equals(expected))
            throw Problem.conflict("考试策略已变化，请刷新后重试");
    }
    public void notifyAllCandidates(long id,String title,String content){
        db.update("""
            insert into notification(user_id,title,content)
            select user_id,?,? from exam_candidate where exam_id=? and enabled=1
            """,title,content,id);
    }
}
