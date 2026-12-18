package cn.intelliexam.question;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.security.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.math.BigDecimal;
import static cn.intelliexam.question.QuestionInput.*;
import static cn.intelliexam.common.Problem.require;

@Service
public class ImportService {
    private final Db db;
    private final Json json;
    private final QuestionService questions;
    private final CourseAccess access;
    private final Audit audit;
    public ImportService(Db db,Json json,QuestionService questions,CourseAccess access,Audit audit){
        this.db=db;this.json=json;this.questions=questions;this.access=access;this.audit=audit;
    }

    public record Line(int row,List<String> fields,String warning,String field,String reason,boolean duplicate){}
    public record Preview(String id,List<String> columns,List<Line> lines,boolean confirmed){}
    public record Batch(List<WorkbookIO.Source> rows){}
    public record Receipt(String id,int imported,List<String> questionIds){}
    private static final Map<String,String> TYPES=Map.of("单选","SINGLE","多选","MULTIPLE","判断","TRUE_FALSE","简答","SHORT","填空","FILL");
    private static final Map<String,String> LEVELS=Map.of("简单","EASY","中等","MEDIUM","困难","HARD");

    private List<String> split(String value){
        if(value.isBlank())return List.of();
        return Arrays.stream(value.split("[|；;]")).map(String::strip).filter(s->!s.isEmpty()).toList();
    }

    private QuestionInput parse(long bank,List<String> f,Map<String,Long> points) {
        require(f!=null&&f.size()==WorkbookIO.COLUMNS.size()&&f.stream().noneMatch(Objects::isNull),"列数不符");
        String type=f.get(1).replace("题",""),level=f.get(6);
        String kind=TYPES.getOrDefault(type,type);
        level=LEVELS.getOrDefault(level,level);
        BigDecimal score;
        try{score=new BigDecimal(f.get(7));}catch(Exception e){throw Problem.bad("分值不是数字");}
        List<Choice> options=new ArrayList<>();
        List<String> answers=split(f.get(4));
        String reference=f.get(12);
        List<Criterion> rubric=new ArrayList<>();
        if(kind.equals("TRUE_FALSE")){
            options=List.of(new Choice("T","正确"),new Choice("F","错误"));
            answers=List.of(switch(f.get(4)){case "正确","对","是","√"->"T";case "错误","错","否","×"->"F";default->f.get(4);});
        }else if(kind.equals("SHORT")){
            if(reference.isBlank())reference=f.get(4);
            answers=List.of();
            String raw=f.get(10);
            if(raw.startsWith("[")){
                try{rubric=Arrays.asList(json.read(raw,Criterion[].class));}
                catch(Exception e){throw Problem.bad("采分点 JSON 无效");}
            }else for(String entry:split(raw)){
                String[] pair=entry.split("[:：]",2);
                require(pair.length==2,"采分点格式应为 名称:分数");
                try{rubric.add(new Criterion("r"+rubric.size(),pair[0],new BigDecimal(pair[1].strip()),"","",BigDecimal.ZERO));}
                catch(NumberFormatException e){throw Problem.bad("采分点分数无效");}
            }
        }else if(kind.equals("FILL")){
            if(reference.isBlank())reference=f.get(4);
        }else{
            if(f.get(3).startsWith("[")){
                try{options=Arrays.asList(json.read(f.get(3),Choice[].class));}
                catch(Exception e){throw Problem.bad("选项 JSON 无效");}
            }else for(String entry:split(f.get(3))){
                String[] pair=entry.split("[:：]",2);
                options.add(new Choice(pair.length==2?pair[0]:String.valueOf((char)('A'+options.size())),pair[pair.length-1]));
            }
        }
        List<Long> tags=new ArrayList<>(),attachments=new ArrayList<>();
        for(String path:split(f.get(8))){
            require(points.containsKey(path),"知识点路径不存在："+path);
            tags.add(points.get(path));
        }
        try{for(String s:split(f.get(13)))attachments.add(Long.parseLong(s));}
        catch(Exception e){throw Problem.bad("附件ID 无效");}
        return QuestionRules.validate(new QuestionInput(bank,f.getFirst(),kind,f.get(2),level,score,options,
            answers,reference,f.get(5),Set.of("1","是","true").contains(f.get(11)),rubric,f.get(9),tags,attachments,null));
    }

    private Map<String,Long> pointMap(long course){
        Map<String,Long> points=new HashMap<>();
        questions.paths(course).forEach((id,path)->points.put(path,id));
        return points;
    }

    public Preview preview(long bank,String name,byte[] input){
        long course=questions.authorize(bank);
        String hash=Crypto.digest(input);
        var previous=db.find("select id,preview_json,confirmed_at from import_batch where bank_id=? and created_by=? and input_hash=?",
            bank,Actor.userId(),hash);
        if(previous.isPresent()){
            Row b=previous.get();
            return new Preview(b.str("id"),WorkbookIO.COLUMNS,List.of(json.read(b.str("previewJson"),Line[].class)),b.get("confirmedAt")!=null);
        }
        List<WorkbookIO.Source> sources=WorkbookIO.read(name,input);
        List<Line> lines=new ArrayList<>();
        Set<String> seen=new HashSet<>(),numbers=new HashSet<>();
        var points=pointMap(course);
        for(var src:sources){
            String issue="",field="";
            boolean duplicate=false;
            try{
                if(src.warning().startsWith("禁止公式"))throw Problem.bad(src.warning());
                var q=parse(bank,src.fields(),points);
                duplicate=!seen.add(QuestionRules.fingerprint(q.stem())) ||
                    q.externalNo()!=null&&!numbers.add(q.externalNo().toLowerCase(Locale.ROOT)) ||
                    questions.duplicate(bank,q.stem(),q.externalNo());
            }catch(Problem e){
                issue=e.getMessage();
                field="题目";
                for(String col:WorkbookIO.COLUMNS)if(issue.contains(col)){field=col;break;}
            }
            lines.add(new Line(src.row(),src.fields(),src.warning(),field,issue,duplicate));
        }
        String serialized=json.write(lines);
        require(serialized.length()<=3000000,"预览结果过大，请拆分批次");
        long id=db.insert("""
            insert into import_batch(bank_id,input_hash,created_by,preview_json) values(?,?,?,?)
            """,bank,hash,Actor.userId(),serialized);
        return new Preview(String.valueOf(id),WorkbookIO.COLUMNS,lines,false);
    }

    @Transactional
    public Receipt confirm(long id,Batch data){
        var b=db.one("select * from import_batch where id=? and created_by=? for update",id,Actor.userId());
        long bank=b.id("bankId");
        long course=questions.authorize(bank);
        if(b.get("confirmedAt")!=null)return json.read(b.str("receiptJson"),Receipt.class);
        var lines=json.read(b.str("previewJson"),Line[].class);
        List<WorkbookIO.Source> selected=data==null||data.rows()==null?
            Arrays.stream(lines).filter(l->l.reason().isEmpty()&&!l.duplicate()&&l.warning().isEmpty())
                .map(l->new WorkbookIO.Source(l.row(),l.fields(),l.warning())).toList():data.rows();
        require(!selected.isEmpty()&&selected.size()<=lines.length,"请选择已核对的数据行");
        access.lock(course);
        var points=pointMap(course);
        var available=new HashSet<Integer>();
        for(var line:lines)available.add(line.row());
        List<String> result=new ArrayList<>();
        for(var src:selected){
            require(src!=null&&available.remove(src.row()),"行号不存在或重复");
            try{
                var q=parse(bank,src.fields(),points);
                require(!questions.duplicate(bank,q.stem(),q.externalNo()),"题干或外部题号疑似重复");
                result.add(questions.save(null,q).str("id"));
            }catch(Problem e){throw Problem.bad("第 "+src.row()+" 行："+e.getMessage());}
        }
        var receipt=new Receipt(String.valueOf(id),result.size(),result);
        db.update("update import_batch set confirmed_at=utc_timestamp(3),receipt_json=? where id=?",json.write(receipt),id);
        audit.record("IMPORT_CONFIRM",id,"待审 "+result.size()+" 题");
        return receipt;
    }

    public List<Row> plan(long bank){
        questions.authorize(bank);
        return db.list("""
            select min(id) as first_id,max(id) as last_id,min(n) as first_row,max(n) as last_row
            from (select id,row_number() over(order by id) n from question where bank_id=? and archived=0) q
            group by (n-1) div 1000 order by min(id)
            """,bank);
    }

    /** 各批次用有界的主键区间读取，归档导致数量变化时要求刷新计划，避免漏题或跨页重复。 */
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public byte[] export(long bank,long after,Long through,Integer expected){
        questions.authorize(bank);
        var rows=db.list("""
            select q.external_no,v.id,v.kind,v.stem,v.correct_json,v.explanation,v.difficulty,v.points,v.source,
                   v.rubric_json,v.partial_credit,v.reference_text
            from question q join question_version v on q.id=v.question_id and q.latest_version=v.version
            where q.bank_id=? and q.archived=0 and q.id>? and q.id<=? order by q.id limit 1001
            """,bank,after,through==null?Long.MAX_VALUE:through);
        if(rows.size()>1000 || expected!=null&&rows.size()!=expected)
            throw Problem.conflict("数据量超过单批上限或题库发生变化，请刷新分批导出计划");
        Object[] versions=rows.stream().map(Row::id).toArray();
        String where=" where question_version_id in ("+String.join(",",Collections.nCopies(rows.size(),"?"))+")";
        Map<Long,List<Choice>> options=new HashMap<>();
        Map<Long,List<String>> paths=new HashMap<>(), files=new HashMap<>();
        if(!rows.isEmpty()){
            for(var r:db.list("select question_version_id,option_id,content from question_option"+where+" order by sort_no",versions))
                options.computeIfAbsent(r.id("questionVersionId"), k->new ArrayList<>()).add(new Choice(r.str("optionId"),r.str("content")));
            for(var r:db.list("select question_version_id,point_path from question_knowledge"+where,versions))
                paths.computeIfAbsent(r.id("questionVersionId"), k->new ArrayList<>()).add(r.str("pointPath"));
            for(var r:db.list("select question_version_id,file_id from question_attachment"+where,versions))
                files.computeIfAbsent(r.id("questionVersionId"), k->new ArrayList<>()).add(r.str("fileId"));
        }
        List<List<String>> data=new ArrayList<>();
        for(var q:rows){
            String tags=String.join("|",paths.getOrDefault(q.id(),List.of()));
            data.add(List.of(Objects.toString(q.get("externalNo"),""),q.str("kind"),q.str("stem"),
                json.write(options.getOrDefault(q.id(),List.of())),String.join("|",json.strings(q.str("correctJson"))),
                q.str("explanation"),q.str("difficulty"),q.str("points"),tags,q.str("source"),
                q.str("rubricJson"),q.yes("partialCredit")?"是":"否",q.str("referenceText"),
                String.join("|",files.getOrDefault(q.id(),List.of()))));
        }
        audit.record("QUESTION_EXPORT",bank,"导出 "+data.size()+" 题，起始 "+after);
        return WorkbookIO.write("题库",WorkbookIO.COLUMNS,data);
    }
}
