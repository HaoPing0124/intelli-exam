package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.question.FileGrant;
import cn.intelliexam.security.Actor;
import java.math.BigDecimal;
import java.util.*;
import java.security.SecureRandom;
import org.springframework.stereotype.Service;

/** 仅以白名单列重建学生卷。这个对象不携带答案、解析、难度、评分表或任何个人数据。 */
@Service
public class StudentSheet implements FileGrant {
    public record Choice(String id,String content){}
    public record Item(String id,String sectionId,String sectionTitle,String kind,String stem,BigDecimal points,
                       List<Choice> options,List<String> fileIds){}
    public record Sheet(String versionId,List<Item> items){}
    private final Db db;
    private final Json json;
    private final SecureRandom random=new SecureRandom();
    public StudentSheet(Db db,Json json){this.db=db;this.json=json;}

    public Sheet read(long vid){
        var rows=db.list("""
            select p.id,p.section_id,s.title as section_title,v.kind,v.stem,p.points
            from paper_version h join paper_question p on h.id=p.paper_version_id
            join paper_section s on p.section_id=s.id join question_version v on v.id=p.question_version_id
            where h.id=? and h.state='PUBLISHED' and v.review_status='APPROVED' order by s.sort_no,p.sort_no
            """,vid);
        if(rows.isEmpty())throw Problem.missing();
        Map<Long,List<Choice>> choices=new HashMap<>();
        Map<Long,List<String>> files=new HashMap<>();
        for(var r:db.list("""
            select p.id,o.option_id,o.content from paper_question p join question_option o on p.question_version_id=o.question_version_id
            where p.paper_version_id=? order by p.id,o.sort_no
            """,vid))choices.computeIfAbsent(r.id(),k->new ArrayList<>()).add(new Choice(r.str("optionId"),r.str("content")));
        for(var r:db.list("""
            select p.id,f.file_id from paper_question p join question_attachment f on p.question_version_id=f.question_version_id
            where p.paper_version_id=? order by p.id,f.file_id
            """,vid))files.computeIfAbsent(r.id(),k->new ArrayList<>()).add(r.str("fileId"));
        return new Sheet(String.valueOf(vid),rows.stream().map(r->new Item(r.str("id"),r.str("sectionId"),
            r.str("sectionTitle"),r.str("kind"),r.str("stem"),r.decimal("points"),
            List.copyOf(choices.getOrDefault(r.id(),List.of())),List.copyOf(files.getOrDefault(r.id(),List.of())))).toList());
    }

    public void allocate(long attempt,Sheet sheet,boolean questions,boolean options){
        Map<String,List<Item>> sections=new LinkedHashMap<>();
        for(var item:sheet.items())sections.computeIfAbsent(item.sectionId(),k->new ArrayList<>()).add(item);
        List<Object[]> rows=new ArrayList<>();
        for(var section:sections.values()){
            if(questions)Collections.shuffle(section,random);
            for(var item:section){
                var order=new ArrayList<>(item.options().stream().map(Choice::id).toList());
                if(options)Collections.shuffle(order,random);
                rows.add(new Object[]{attempt,item.id(),rows.size()+1,json.write(order)});
            }
        }
        db.batch("insert into attempt_question(attempt_id,paper_question_id,sort_no,option_order_json) values(?,?,?,?)",rows);
    }

    public List<Row> personalized(long attempt,Sheet sheet){
        Map<String,Item> byId=new HashMap<>();
        for(var item:sheet.items())byId.put(item.id(),item);
        var rows=db.list("""
            select q.id,q.paper_question_id,q.option_order_json,q.sort_no,a.selected_json,a.free_text,a.marked,
                   coalesce(a.version,0) version,a.saved_at from attempt_question q left join exam_answer a on q.id=a.item_id
            where q.attempt_id=? order by q.sort_no
            """,attempt);
        for(var r:rows){
            var item=byId.get(r.remove("paperQuestionId"));
            var order=json.strings((String)r.remove("optionOrderJson"));
            var raw=(String)r.remove("selectedJson");
            var chosen=raw==null?List.<String>of():json.strings(raw);
            var opts=new ArrayList<Choice>();
            var selected=new ArrayList<String>();
            for(String id:order){
                var opt=item.options().stream().filter(o->o.id().equals(id)).findFirst().orElseThrow();
                String token="opt_"+(opts.size()+1);
                opts.add(new Choice(token,opt.content()));
                if(chosen.contains(id))selected.add(token);
            }
            r.with("sectionTitle",item.sectionTitle()).with("sectionId",item.sectionId()).with("kind",item.kind())
                .with("stem",item.stem()).with("points",item.points()).with("options",opts).with("fileIds",item.fileIds())
                .with("selectedOptionIds",selected).with("marked",r.yes("marked")).with("freeText",Objects.toString(r.get("freeText"),""));
        }
        return rows;
    }
    @Override public boolean permits(Actor actor,long fileId){
        return actor.grants().contains("exam.take")&&db.count("""
            select exists(select 1 from exam_attempt a join attempt_question q on q.attempt_id=a.id
              join paper_question p on p.id=q.paper_question_id join question_attachment f on p.question_version_id=f.question_version_id
              where a.user_id=? and a.status='IN_PROGRESS' and a.deadline_at>utc_timestamp(3) and f.file_id=?)
            """,actor.uid(),fileId)==1;
    }
}
