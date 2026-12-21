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
                       List<String> options,List<String> fileIds){
        public Item{
            options=List.copyOf(options);
            fileIds=List.copyOf(fileIds);
        }
    }
    public record Sheet(String versionId,List<Item> items){
        public Sheet{
            items=List.copyOf(items);
            if(items.isEmpty()||items.stream().map(Item::id).distinct().count()!=items.size())
                throw new IllegalArgumentException("试卷题量无效");
        }
    }
    // 命题人可以自定义选项 ID。仅本次请求使用原 ID，缓存中只保留按固定位置排列的文本。
    record Prepared(Sheet sheet,Map<String,List<String>> keys){
        String versionId(){return sheet.versionId();}
    }
    private final PaperCache cache;
    private final Db db;
    private final Json json;
    private final SecureRandom random=new SecureRandom();
    public StudentSheet(Db db,Json json,PaperCache cache){this.db=db;this.json=json;this.cache=cache;}

    Prepared read(long vid,long remaining){
        var sheet=cache.read(vid,remaining,false,this::load);
        Map<String,List<String>> keys=new HashMap<>();
        for(var r:db.list("""
            select p.id,o.option_id from paper_question p left join question_option o on p.question_version_id=o.question_version_id
            where p.paper_version_id=? order by p.id,o.sort_no
            """,vid)){
            var ids=keys.computeIfAbsent(r.str("id"),k->new ArrayList<>());
            if(r.get("optionId")!=null)ids.add(r.str("optionId"));
        }
        if(!matches(sheet,keys)){
            // JSON 格式正确的旧数据也可能缺题或缺选项。清理两级后仍走限流及合并加载，只重试一次。
            cache.invalidate(vid);
            sheet=cache.read(vid,remaining,false,this::load);
            if(!matches(sheet,keys)){
                cache.invalidate(vid);
                throw Problem.unavailable("试卷结构不完整，请稍后重试");
            }
        }
        return new Prepared(sheet,keys);
    }

    private static boolean matches(Sheet sheet,Map<String,List<String>> keys){
        return keys.size()==sheet.items().size()&&sheet.items().stream().allMatch(item->
            keys.containsKey(item.id())&&item.options().size()==keys.get(item.id()).size());
    }

    void warm(long vid,long remaining){
        cache.read(vid,remaining,true,this::load);
    }

    Sheet load(long vid){
        var rows=db.list("""
            select h.question_count,p.id,p.section_id,s.title as section_title,v.kind,v.stem,p.points
            from paper_version h join paper_question p on h.id=p.paper_version_id
            join paper_section s on p.section_id=s.id join question_version v on v.id=p.question_version_id
            where h.id=? and h.state='PUBLISHED' and v.review_status='APPROVED' order by s.sort_no,p.sort_no
            """,vid);
        if(rows.isEmpty()||rows.size()!=rows.getFirst().num("questionCount"))throw Problem.missing();
        Map<Long,List<String>> choices=new HashMap<>();
        Map<Long,List<String>> files=new HashMap<>();
        for(var r:db.list("""
            select p.id,o.content from paper_question p join question_option o on p.question_version_id=o.question_version_id
            where p.paper_version_id=? order by p.id,o.sort_no
            """,vid))choices.computeIfAbsent(r.id(),k->new ArrayList<>()).add(r.str("content"));
        for(var r:db.list("""
            select p.id,f.file_id from paper_question p join question_attachment f on p.question_version_id=f.question_version_id
            where p.paper_version_id=? order by p.id,f.file_id
            """,vid))files.computeIfAbsent(r.id(),k->new ArrayList<>()).add(r.str("fileId"));
        return new Sheet(String.valueOf(vid),rows.stream().map(r->new Item(r.str("id"),r.str("sectionId"),
            r.str("sectionTitle"),r.str("kind"),r.str("stem"),r.decimal("points"),
            choices.getOrDefault(r.id(),List.of()),files.getOrDefault(r.id(),List.of()))).toList());
    }

    void allocate(long attempt,Prepared prepared,boolean questions,boolean options){
        Map<String,List<Item>> sections=new LinkedHashMap<>();
        for(var item:prepared.sheet().items())sections.computeIfAbsent(item.sectionId(),k->new ArrayList<>()).add(item);
        List<Object[]> rows=new ArrayList<>();
        for(var section:sections.values()){
            if(questions)Collections.shuffle(section,random);
            for(var item:section){
                var order=new ArrayList<>(prepared.keys().get(item.id()));
                if(options)Collections.shuffle(order,random);
                rows.add(new Object[]{attempt,item.id(),rows.size()+1,json.write(order)});
            }
        }
        db.batch("insert into attempt_question(attempt_id,paper_question_id,sort_no,option_order_json) values(?,?,?,?)",rows);
    }

    List<Row> personalized(long attempt,Prepared prepared){
        Map<String,Item> byId=new HashMap<>();
        for(var item:prepared.sheet().items())byId.put(item.id(),item);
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
                var position=prepared.keys().get(item.id()).indexOf(id);
                String token="opt_"+(opts.size()+1);
                opts.add(new Choice(token,item.options().get(position)));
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
