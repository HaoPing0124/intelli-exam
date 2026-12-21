package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static cn.intelliexam.common.Problem.require;

@Service
public class AnswerBook {
    public record Change(Long itemId,Integer expectedVersion,List<String> selectedOptionIds,String freeText,Boolean marked,String requestId){}
    private final Db db;
    private final Json json;
    public AnswerBook(Db db,Json json){this.db=db;this.json=json;}
    public static void key(String id){
        require(id!=null&&id.matches("[A-Za-z0-9_:.\\-]{1,100}"),"请求标识无效");
    }
    public static List<String> resolve(String kind,List<String> order,List<String> supplied,String text){
        var ids=supplied==null?List.<String>of():supplied;
        require(text.length()<=20000,"每题文本最多 20000 字");
        if("SHORT".equals(kind)||"FILL".equals(kind)){
            require(ids.isEmpty(),"文本题不能提交选项");
            return List.of();
        }
        require(text.isEmpty()&&ids.size()<=order.size()&&("MULTIPLE".equals(kind)||ids.size()<=1),"非多选题最多选择一项");
        Set<String> items=new HashSet<>(ids);
        List<String> stored=new ArrayList<>();
        for(int i=0;i<order.size();i++)if(items.contains("opt_"+(i+1)))stored.add(order.get(i));
        require(stored.size()==ids.size(),"选项重复或不属于本题");
        return stored;
    }

    private Row snapshot(Row item,List<String> order){
        var selected=item.get("selectedJson")==null?List.<String>of():json.strings(item.str("selectedJson"));
        return new Row().with("itemId",item.str("id")).with("version",item.num("version"))
            .with("selectedOptionIds",selected.stream().map(id->"opt_"+(order.indexOf(id)+1)).toList())
            .with("freeText",Objects.toString(item.get("freeText"),"")).with("marked",item.yes("marked"))
            .with("savedAt",item.time("savedAt"));
    }

    /** 调用方已获得作答排他锁。先校验全部变更，再写入，交卷携带的多个答案要么全部成功要么全部回滚。 */
    @Transactional(propagation=Propagation.MANDATORY)
    public List<Row> save(Row attempt,Map<Long,Change> changes,Instant now){
        if(changes.isEmpty())return List.of();
        var params=new ArrayList<Object>();params.add(attempt.id());params.addAll(changes.keySet());
        var rows=db.list("""
            select q.id,q.option_order_json,v.kind,a.selected_json,a.free_text,a.answered,a.marked,a.saved_at,
                a.request_id,a.request_hash,coalesce(a.version,0) version
            from attempt_question q join paper_question p on p.id=q.paper_question_id
            join question_version v on v.id=p.question_version_id left join exam_answer a on a.item_id=q.id
            where q.attempt_id=? and q.id in (
            """+String.join(",",Collections.nCopies(changes.size(),"?"))+")",params.toArray());
        if(rows.size()!=changes.size())throw Problem.missing();
        var values=new ArrayList<Object[]>();
        var result=new ArrayList<Row>();
        var conflicts=new ArrayList<Row>();
        int delta=0;
        for(var row:rows){
            var change=changes.get(row.id());
            key(change.requestId());
            require(change.expectedVersion()!=null&&change.expectedVersion()>=0,"请附带当前题目答案版本");
            if(change.itemId()!=null)require(change.itemId()==row.id(),"题号与请求路径不符");
            var order=json.strings(row.str("optionOrderJson"));
            String text=Objects.toString(change.freeText(),"");
            var stored=resolve(row.str("kind"),order,change.selectedOptionIds(),text);
            boolean marked=Boolean.TRUE.equals(change.marked());
            String hash=Crypto.digest(json.write(List.of(change.expectedVersion(),stored,text,marked)));
            if(change.requestId().equals(row.str("requestId"))){
                if(!hash.equals(row.str("requestHash")))throw Problem.conflict("保存请求标识已用于不同内容");
                result.add(snapshot(row,order));
                continue;
            }
            if(change.expectedVersion()!=row.num("version")){
                conflicts.add(snapshot(row,order));continue;
            }
            boolean answered=!stored.isEmpty()||!text.isBlank();
            delta+=Boolean.compare(answered,row.yes("answered"));
            int version=row.num("version")+1;
            values.add(new Object[]{row.id(),json.write(stored),text,marked,answered,version,change.requestId(),hash,now});
            result.add(new Row().with("itemId",row.str("id")).with("version",version).with("savedAt",now));
        }
        if(!conflicts.isEmpty())throw new Problem(409,"ANSWER_VERSION_CONFLICT","答案在其他窗口有变更，请逐题确认",
            Map.of("conflicts",conflicts));
        db.batch("""
            insert into exam_answer(item_id,selected_json,free_text,marked,answered,version,request_id,request_hash,saved_at)
            values(?,?,?,?,?,?,?,?,?) as incoming on duplicate key update selected_json=incoming.selected_json,
            free_text=incoming.free_text,marked=incoming.marked,answered=incoming.answered,version=incoming.version,
            request_id=incoming.request_id,request_hash=incoming.request_hash,saved_at=incoming.saved_at
            """,values);
        db.update("update exam_attempt set answered_count=answered_count+?,seen_at=? where id=?",delta,now,attempt.id());
        attempt.put("answeredCount",attempt.num("answeredCount")+delta);
        return result;
    }
}
