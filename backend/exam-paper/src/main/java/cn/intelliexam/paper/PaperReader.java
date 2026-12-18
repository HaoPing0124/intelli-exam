package cn.intelliexam.paper;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.security.Actor;
import cn.intelliexam.question.QuestionInput;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class PaperReader {
    private final Db db;
    private final CourseAccess access;
    private final Json json;
    public PaperReader(Db db,CourseAccess access,Json json){this.db=db;this.access=access;this.json=json;}
    private static final String HEAD = """
        select p.id,p.course_id,v.id as version_id,v.title,v.minutes,v.question_count,v.total,
               v.version,v.state,v.published_at,v.created_at,v.source_version_id,p.latest_version
        from paper p join paper_version v on p.id=v.paper_id
        """;

    public Page<Row> list(long course,String query,boolean published,int page,int size){
        Actor.require("paper.manage");access.teacher(course);
        String selector=published?"v.state='PUBLISHED'":"p.latest_version=v.version";
        return db.page(HEAD+" where p.course_id=? and p.archived=0 and "+selector+
            " and v.title like ? order by v.id desc",page,size,course,"%"+query+"%");
    }
    public Row forPublication(long course,long version){
        Actor.require("exam.manage");access.teacher(course);
        return db.one(HEAD+" where v.id=? and p.course_id=? and v.state='PUBLISHED' and p.archived=0",version,course);
    }

    public Row detail(long id,Integer version){
        Actor.require("paper.manage");
        var h=version==null?db.one(HEAD+" where p.id=? and p.latest_version=v.version",id):
            db.one(HEAD+" where p.id=? and v.version=?",id,version);
        access.teacher(h.id("courseId"));
        long vid=h.id("versionId");
        h.put("history",db.list("select id,version,state from paper_version where paper_id=? order by version desc",id));
        var sections=db.list("select id,title from paper_section where paper_version_id=? order by sort_no",vid);
        var questions=db.list("""
            select a.id,a.section_id,a.question_id,v.id as version_id,v.version,v.kind,v.stem,v.difficulty,
                a.points,v.points as original_points,a.credit_point_id,v.explanation,v.correct_json,v.reference_text,
                v.rubric_json,v.partial_credit,q.archived,b.name as bank_name
            from paper_question a join question_version v on a.question_version_id=v.id
            join question q on a.question_id=q.id join question_bank b on b.id=q.bank_id
            where a.paper_version_id=? order by a.section_id,a.sort_no
            """,vid);
        Map<Long,List<Row>> choices=new HashMap<>(),children=new HashMap<>();
        Map<Long,List<String>> files=new HashMap<>();
        for(var opt:db.list("""
            select a.id as row_id,o.option_id as id,o.content from question_option o
            join paper_question a on a.question_version_id=o.question_version_id
            where a.paper_version_id=? order by a.id,o.sort_no
            """,vid)){
            long row=opt.id("rowId");opt.remove("rowId");
            choices.computeIfAbsent(row,k->new ArrayList<>()).add(opt);
        }
        for(var f:db.list("""
            select a.id,f.file_id from question_attachment f join paper_question a on a.question_version_id=f.question_version_id
            where a.paper_version_id=? order by a.id,f.file_id
            """,vid))files.computeIfAbsent(f.id(),k->new ArrayList<>()).add(f.str("fileId"));
        for(var r:questions){
            r.put("correct",json.strings((String)r.remove("correctJson")));
            r.put("rubric",json.read((String)r.remove("rubricJson"),QuestionInput.Criterion[].class));
            r.put("options",choices.getOrDefault(r.id(),List.of()));
            r.put("fileIds",files.getOrDefault(r.id(),List.of()));
            children.computeIfAbsent(r.id("sectionId"),k->new ArrayList<>()).add(r);
        }
        for(var s:sections)s.put("items",children.get(s.id()));
        h.put("sections",sections);
        db.find("""
            select algorithm,cast(seed as char) seed,rule_json,report_json,compared_version_id,
            json_length(candidates_json) as candidates from paper_rule where paper_version_id=?
            """,vid).ifPresent(rule->{
                rule.put("rule",json.object((String)rule.remove("ruleJson")));
                rule.put("report",json.object((String)rule.remove("reportJson")));
                h.put("generation",rule);
            });
        return h;
    }
}
