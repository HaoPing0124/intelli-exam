package cn.intelliexam.paper;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Service;
import java.util.*;
import static cn.intelliexam.paper.Blueprint.*;

@Service
public class Inventory {
    private final Db db;
    private final CourseAccess access;
    public Inventory(Db db,CourseAccess access){this.db=db;this.access=access;}

    /** 一条查询固定题目和标签。只有授课教师能取得本课审核通过的最新版本。 */
    public List<Item> read(long course,Blueprint bp){
        Actor.require("paper.manage");
        access.teacher(course);
        if(bp!=null){
            bp.validate();
            for(var q:bp.quotas())access.assertPoint(course,q.pointId());
        }
        var banks=bp==null?List.<Long>of():bp.bankIds();
        var params=new ArrayList<Object>();
        params.add(bp==null?0:bp.recentDays());params.add(course);
        String sql="""
            select q.id,q.exposure,v.id as version_id,v.kind,v.difficulty,
                   (q.last_used_at>date_sub(utc_timestamp(3),interval ? day)) as recent,k.point_id
            from question_bank b join question q on b.id=q.bank_id
            join question_version v on q.id=v.question_id and q.latest_version=v.version
            left join question_knowledge k on k.question_version_id=v.id
            where b.course_id=? and q.archived=0 and v.review_status='APPROVED'
            """;
        if(!banks.isEmpty()){
            String marks=String.join(",",Collections.nCopies(banks.size(),"?"));
            params.addAll(banks);
            sql+=" and b.id in ("+marks+")";
            if(db.count("select count(*) from question_bank where course_id=? and id in ("+marks+")",
                params.subList(1,params.size()).toArray())!=banks.size())throw Problem.missing();
        }
        Map<Long,Item> items=new LinkedHashMap<>();
        for(var r:db.list(sql+" order by q.id,k.point_id",params.toArray())){
            var item=items.computeIfAbsent(r.id(),id->new Item(id,r.id("versionId"),r.str("kind"),
                r.str("difficulty"),r.num("exposure"),new TreeSet<>(),r.yes("recent")));
            if(r.get("pointId")!=null)item.tags().add(r.id("pointId"));
        }
        return List.copyOf(items.values());
    }

    /** 参照卷由服务端限定在本课程最近冻结的版本。只保存原题集合，不读答案。 */
    public Set<Long> reference(long course,Quality.Optimization options){
        Actor.require("paper.manage");
        access.teacher(course);
        for(var target:options.targets())access.assertPoint(course,target.pointId());
        if(!options.avoidLast())return Set.of();
        var ids=new TreeSet<Long>();
        for(var row:db.list("""
            select question_id from paper_question where paper_version_id=(
                select v.id from paper_version v join paper p on p.id=v.paper_id
                where p.course_id=? and p.archived=0 and v.state='PUBLISHED'
                order by v.published_at desc,v.id desc limit 1)
            """,course))ids.add(row.id("questionId"));
        return ids;
    }

    public record Summary(int count,Map<String,Map<String,Integer>> breakdown,Map<Long,Integer> tags,double averageExposure){}
    public Summary summary(long course){
        var list=read(course,null);
        Map<String,Map<String,Integer>> byType=new TreeMap<>();
        Map<Long,Integer> tags=new TreeMap<>();
        for(var i:list){
            byType.computeIfAbsent(i.kind(),k->new TreeMap<>()).merge(i.level(),1,Integer::sum);
            for(long id:i.tags())tags.merge(id,1,Integer::sum);
        }
        return new Summary(list.size(),byType,tags,list.stream().mapToInt(Item::exposure).average().orElse(0));
    }
}
