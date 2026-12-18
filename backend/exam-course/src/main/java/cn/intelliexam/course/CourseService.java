package cn.intelliexam.course;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.time.ZoneId;
import java.util.*;

@Service
public class CourseService {
    private final Db db;
    private final CourseAccess access;
    private final Audit audit;
    public CourseService(Db db,CourseAccess access,Audit audit){this.db=db;this.access=access;this.audit=audit;}

    public record Info(String name,String term,String description,String timezone,Integer version) {}

    public static String clean(String name,int max) {
        Problem.require(name!=null,"请填写名称");
        String value=Normalizer.normalize(name,Normalizer.Form.NFKC).strip().replaceAll("\\s+"," ");
        Problem.require(!value.isBlank() && value.length()<=max && value.chars().noneMatch(Character::isISOControl),
            "名称不能为空，最多 "+max+" 个字符");
        return value;
    }

    public static String normalized(String name) {
        return clean(name,120).replace(" ","").toLowerCase(Locale.ROOT);
    }

    public String config(String key) {
        return db.one("select config_value from sys_config where config_key=?",key).str("configValue");
    }

    private Info checked(Info data){
        String term=data.term()==null?config("term"):data.term().strip();
        String description=Objects.toString(data.description(),"").strip();
        String zone=data.timezone()==null?config("timezone"):data.timezone();
        Problem.require(ZoneId.getAvailableZoneIds().contains(zone),"时区无效");
        Problem.require(term.length()<=60 && description.length()<=2000,"学期或简介过长");
        return new Info(clean(data.name(),120),term,description,zone,data.version());
    }

    @Transactional
    public Row create(Info data, boolean separate) {
        var user=Actor.require("course.manage");
        Info course=checked(data);
        String key=normalized(course.name());
        // 锁教师行，避免并发同名创建在两次查询之间都判断为不存在。
        db.one("select id from sys_user where id=? for update",user.uid());
        if(!separate && db.count("""
            select count(*) from course where created_by=? and term=? and norm_name=? and visibility<>'ARCHIVED'
            """,user.uid(),course.term(),key)>0) throw new Problem(409,"COURSE_DUPLICATE","当前学期已有同名课程，请选择已有课程或明确另建");
        long id=db.insert("""
            insert into course(code,name,norm_name,term,description,timezone,created_by) values(?,?,?,?,?,?,?)
            ""","C-"+Crypto.token(8),course.name(),key,course.term(),course.description(),course.timezone(),user.uid());
        db.update("insert into course_teacher(course_id,teacher_id) values(?,?)",id,user.uid());
        audit.record("COURSE_CREATE",id,"私有草稿");
        return access.teacher(id);
    }

    @Transactional
    public Row update(long id,Info data){
        Actor.require("course.manage");
        Row row=access.lock(id);
        access.checkVersion(row,data.version());
        Info d=checked(data);
        db.update("""
            update course set name=?,norm_name=?,term=?,description=?,timezone=?,version=version+1 where id=?
            """,d.name(),normalized(d.name()),d.term(),d.description(),d.timezone(),id);
        audit.record("COURSE_UPDATE",id,"原版本 "+row.num("version"));
        return access.teacher(id);
    }

    @Transactional
    public void collaborate(long id,String account,boolean remove){
        Actor.require("course.manage");
        var c=access.lock(id);
        access.owner(c);
        long target=findUser(account,"TEACHER");
        Problem.require(target!=Actor.userId(),"不能变更负责人");
        if(remove){
            if(db.update("delete from course_teacher where course_id=? and teacher_id=?",id,target)!=1)throw Problem.missing();
        }else db.update("insert into course_teacher(course_id,teacher_id) values(?,?)",id,target);
        db.update("""
            update course set version=version+1,visibility=if(visibility='PUBLISHED',visibility,
              if((select count(*) from course_teacher where course_id=?)>1,'SHARED','PRIVATE')) where id=?
            """,id,id);
        audit.record(remove?"TEACHER_REMOVE":"TEACHER_ADD",id,String.valueOf(target));
    }

    private long findUser(String account,String kind) {
        return db.find("""
            select u.id from sys_user u join sys_user_role ur on u.id=ur.user_id join sys_role r on r.id=ur.role_id
            where u.account=? and r.kind=? and u.enabled=1
            """,clean(account,60),kind).orElseThrow(()->Problem.bad("未找到可用的对应身份账号")).id();
    }

    public void touch(long id){db.update("update course set version=version+1 where id=?",id);}

    @Transactional
    public Row createClass(long courseId,String name) {
        Actor.require("course.manage");
        access.lock(courseId);
        long id=db.insert("insert into teaching_class(course_id,name,invite_code,created_by) values(?,?,?,?)",
            courseId,clean(name,80),Crypto.token(12),Actor.userId());
        db.update("insert into course_class(course_id,class_id) values(?,?)",courseId,id);
        touch(courseId);
        audit.record("CLASS_CREATE",id,"课程 "+courseId);
        return db.one("select id,course_id,name,invite_code,invite_enabled,version from teaching_class where id=?",id);
    }

    @Transactional
    public void bind(long courseId,long classId){
        Actor.require("course.manage");
        access.owner(access.lock(courseId));
        Row origin=db.one("select course_id from teaching_class where id=?",classId);
        access.owner(access.lock(origin.id("courseId")));
        db.update("insert into course_class(course_id,class_id) values(?,?)",courseId,classId);
        touch(courseId);
        audit.record("CLASS_BIND",classId,"课程 "+courseId);
    }

    @Transactional
    public Row changeClass(long id,String name,boolean enabled,boolean rotate,Integer version){
        Actor.require("course.manage");
        long courseId=sourceClass(id);
        Row row=db.one("select id,invite_code,version from teaching_class where id=? for update",id);
        access.checkVersion(row,version);
        db.update("""
            update teaching_class set name=?,invite_enabled=?,invite_code=?,version=version+1 where id=?
            """,clean(name,80),enabled,rotate?Crypto.token(12):row.str("inviteCode"),id);
        touch(courseId);
        audit.record("CLASS_UPDATE",id,"邀请启用="+enabled+"，更新邀请码="+rotate);
        return db.one("select id,name,version,invite_code,invite_enabled from teaching_class where id=?",id);
    }

    private long sourceClass(long id) {
        long course=db.one("select course_id from teaching_class where id=?",id).id("courseId");
        access.lock(course);
        return course;
    }

    @Transactional
    public void roster(long classId,List<String> accounts,boolean remove) {
        Actor.require("course.manage");
        Problem.require(accounts!=null&&!accounts.isEmpty()&&accounts.size()<=200,"每次处理 1 至 200 人");
        long course=sourceClass(classId);
        db.one("select id from teaching_class where id=? for update",classId);
        for(String account:new LinkedHashSet<>(accounts)){
            long student=findUser(account,"STUDENT");
            if(remove) db.update("delete from class_member where class_id=? and user_id=?",classId,student);
            else addMember(classId,student);
        }
        changedMembers(classId,course);
        audit.record(remove?"MEMBER_REMOVE":"MEMBER_ADD",classId,"请求人数 "+accounts.size());
    }

    private void addMember(long classId,long student) {
        db.update("""
            insert into class_member(class_id,user_id) values (?,?) on duplicate key update user_id=user_id
            """,classId,student);
    }
    private void changedMembers(long classId,long course){
        db.update("update teaching_class set version=version+1 where id=?",classId);
        touch(course);
    }

    @Transactional
    public String join(String code) {
        var actor=Actor.require("course.join");
        var row=db.find("select id,course_id from teaching_class where invite_code=?",code)
            .orElseThrow(()->Problem.bad("邀请码无效或班级未开放"));
        long course=row.id("courseId");
        db.one("select id from course where id=? and visibility='PUBLISHED' for share",course);
        db.find("""
            select t.id from teaching_class t join course_class b on b.class_id=t.id and b.course_id=t.course_id
            where t.id=? and t.invite_code=? and t.invite_enabled=1 and b.published=1 for update
            """,row.id(),code).orElseThrow(()->Problem.bad("邀请码无效或班级未开放"));
        addMember(row.id(),actor.uid());
        db.update("update teaching_class set version=version+1 where id=?",row.id());
        audit.record("CLASS_JOIN",row.id(),"学生通过邀请码加入");
        return String.valueOf(course);
    }

    @Transactional
    public void publish(long id,List<Long> classes,Integer version){
        Actor.require("course.manage");
        Problem.require(classes!=null&&!classes.isEmpty()&&classes.size()<=100,"请明确选择教学班");
        var row=access.lock(id);
        access.owner(row);
        access.checkVersion(row,version);
        for(Long cid:new TreeSet<>(classes)){
            if(db.update("update course_class set published=1 where course_id=? and class_id=?",id,cid)!=1)
                throw Problem.missing();
        }
        db.update("update course set visibility='PUBLISHED',version=version+1 where id=?",id);
        audit.record("COURSE_PUBLISH",id,"开放班级 "+classes+"，不额外通知");
    }

    @Transactional
    public Row point(long courseId,Long pointId,String name,Long parent,Integer order,Integer version) {
        Actor.require("course.manage");
        access.lock(courseId);
        name=clean(name,100);
        Long cursor=parent;
        Set<Long> seen=new HashSet<>();
        while(cursor!=null){
            if(!seen.add(cursor)||cursor.equals(pointId))throw Problem.bad("知识点不能成为自己的上级");
            if(seen.size()>50)throw Problem.bad("知识点树超过安全深度");
            var p=db.one("select parent_id from knowledge_point where id=? and course_id=?",cursor,courseId);
            cursor=p.get("parentId")==null?null:p.id("parentId");
        }
        if(order==null)order=(int)db.count("""
            select coalesce(max(sort_no),0)+1 from knowledge_point where course_id=? and parent_id<=>?
            """,courseId,parent);
        Problem.require(order>=0&&order<1000000,"排序越界");
        if(pointId==null) pointId=db.insert("""
            insert into knowledge_point(course_id,parent_id,name,sort_no,created_by) values (?,?,?,?,?)
            """,courseId,parent,name,order,Actor.userId());
        else if(db.update("""
            update knowledge_point set name=?,parent_id=?,sort_no=?,version=version+1
            where id=? and course_id=? and version=?
            """,name,parent,order,pointId,courseId,version)!=1)throw Problem.conflict("知识点已变化");
        touch(courseId);
        audit.record("KNOWLEDGE_EDIT",pointId,"课程 "+courseId);
        return db.one("select id,name,parent_id,sort_no,version from knowledge_point where id=?",pointId);
    }

    @Transactional
    public Row bank(long id,String name) {
        Actor.require("question.manage");
        access.lock(id);
        long bank=db.insert("insert into question_bank(course_id,name,created_by) values(?,?,?)",id,clean(name,100),Actor.userId());
        touch(id);
        audit.record("BANK_CREATE",bank,"课程 "+id);
        return db.one("select id,course_id,name,version from question_bank where id=?",bank);
    }
}
