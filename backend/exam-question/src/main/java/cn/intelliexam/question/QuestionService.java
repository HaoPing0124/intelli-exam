package cn.intelliexam.question;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.security.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionService {
    private final Db db;
    private final CourseAccess access;
    private final Audit audit;
    private final Json json;
    public QuestionService(Db db,CourseAccess access,Audit audit,Json json){
        this.db=db;this.access=access;this.audit=audit;this.json=json;
    }

    public long authorize(long bankId){
        Actor.require("question.manage");
        long course=db.one("select course_id from question_bank where id=?",bankId).id("courseId");
        access.teacher(course);
        return course;
    }

    /** 知识点路径随版本固化，后续重命名不改写旧题。 */
    public Map<Long,String> paths(long courseId){
        var nodes=new HashMap<Long,Row>();
        for(var r:db.list("select id,name,parent_id from knowledge_point where course_id=?",courseId))nodes.put(r.id(),r);
        var result=new LinkedHashMap<Long,String>();
        for(var r:nodes.values()){
            var names=new ArrayDeque<String>();
            Row current=r;
            while(current!=null){
                names.addFirst(current.str("name"));
                current=current.get("parentId")==null?null:nodes.get(current.id("parentId"));
            }
            String path=String.join("/",names);
            if(path.length()>2048)throw Problem.bad("知识点完整路径超过 2048 字符");
            result.put(r.id(),path);
        }
        return result;
    }

    public Row header(long questionId){
        var h=db.one("select id,bank_id,latest_version,archived,external_no from question where id=?",questionId);
        authorize(h.id("bankId"));
        return h;
    }

    public boolean duplicate(long bank,String stem,String externalNo) {
        return db.count("""
            select count(*) from question q join question_version v on q.id=v.question_id and v.version=q.latest_version
            where q.bank_id=? and (q.external_no=? or v.stem_hash=?)
            """,bank,externalNo,QuestionRules.fingerprint(stem))>0;
    }

    @Transactional
    public Row save(Long questionId,QuestionInput raw){
        var input=QuestionRules.validate(raw);
        long courseId=authorize(input.bankId());
        access.lock(courseId);
        int version=1;
        if(questionId==null){
            questionId=db.insert("insert into question(bank_id,external_no,latest_version,created_by) values(?,?,1,?)",
                input.bankId(),input.externalNo(),Actor.userId());
        }else{
            var current=db.one("select latest_version,archived from question where id=? and bank_id=? for update",
                questionId,input.bankId());
            if(current.yes("archived")||!Objects.equals(current.num("latestVersion"),input.expectedVersion()))
                throw Problem.conflict("题目已归档或已由其他教师修改");
            version=current.num("latestVersion")+1;
            db.update("update question set latest_version=?,external_no=? where id=?",version,input.externalNo(),questionId);
        }
        long vid=db.insert("""
            insert into question_version(question_id,version,kind,stem,stem_hash,difficulty,points,correct_json,
                reference_text,explanation,partial_credit,rubric_json,source,created_by)
            values(?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,questionId,version,input.kind(),input.stem(),QuestionRules.fingerprint(input.stem()),
            input.difficulty(),input.points(),json.write(input.correct()),input.referenceText(),input.explanation(),
            input.partialCredit(),json.write(input.rubric()),input.source(),Actor.userId());
        int index=0;
        for(var option:input.options()){
            db.update("insert into question_option(question_version_id,option_id,content,sort_no) values(?,?,?,?)",
                vid,option.id(),option.content(),index++);
        }
        if(!input.pointIds().isEmpty()){
            var map=paths(courseId);
            for(long point:input.pointIds()){
                if(!map.containsKey(point))throw Problem.missing();
                db.update("insert into question_knowledge(question_version_id,point_id,point_path) values(?,?,?)",
                    vid,point,map.get(point));
            }
        }
        for(long fileId:input.fileIds()){
            int n=db.update("""
                insert into question_attachment(question_version_id,file_id)
                select ?,id from file_resource where id=? and course_id=? and purpose='IMAGE' and removed_at is null
                """,vid,fileId,courseId);
            if(n!=1)throw Problem.missing();
        }
        audit.record("QUESTION_REVISION",questionId,"版本 "+version);
        return new Row().with("id",questionId.toString()).with("versionId",String.valueOf(vid)).with("version",version);
    }

    @Transactional
    public void review(long questionId,long versionId,boolean approve,String note){
        var h=header(questionId);
        if(h.yes("archived"))throw Problem.conflict("已归档的题目不能审核");
        int n=db.update("""
            update question_version v join question q on q.id=v.question_id and q.latest_version=v.version
            set v.review_status=?,v.reviewed_by=?,v.reviewed_at=utc_timestamp(3),v.review_note=?
            where v.id=? and q.id=? and q.archived=0 and v.review_status='PENDING'
            """,approve?"APPROVED":"REJECTED",Actor.userId(),QuestionRules.text(note,500),versionId,questionId);
        if(n!=1)throw Problem.conflict("题目版本已变更或已审核");
        audit.record(approve?"QUESTION_APPROVE":"QUESTION_REJECT",versionId,"原题 "+questionId);
    }

    @Transactional
    public void archive(long questionId){
        header(questionId);
        db.update("update question set archived=1 where id=?",questionId);
        audit.record("QUESTION_ARCHIVE",questionId,"保留全部历史版本");
    }

    public Row detail(long id,Integer version) {
        var h=header(id);
        var row=db.one("""
            select q.id,q.bank_id,q.external_no,q.archived,v.id as version_id,v.version,v.kind,v.stem,v.difficulty,
                 v.points,v.correct_json,v.reference_text,v.explanation,v.partial_credit,v.rubric_json,v.source,
                 v.review_status,v.review_note,v.reviewed_at,v.reviewed_by,v.created_at
            from question q join question_version v on q.id=v.question_id where q.id=? and v.version=?
            """,id,version==null?h.num("latestVersion"):version);
        long vid=row.id("versionId");
        var tags=db.list("select point_id,point_path from question_knowledge where question_version_id=?",vid);
        row.put("correct",json.strings((String)row.remove("correctJson")));
        row.put("rubric",json.read((String)row.remove("rubricJson"),QuestionInput.Criterion[].class));
        row.put("options",db.list("""
            select option_id as id,content from question_option where question_version_id=? order by sort_no
            """,vid));
        row.put("tags",tags);
        row.put("pointIds",tags.stream().map(t->t.str("pointId")).toList());
        row.put("fileIds",db.list("select file_id from question_attachment where question_version_id=?",vid)
            .stream().map(f->f.str("fileId")).toList());
        return row;
    }
}
