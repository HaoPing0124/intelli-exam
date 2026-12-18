package cn.intelliexam.paper;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import cn.intelliexam.course.CourseAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import static cn.intelliexam.common.Problem.require;
import static cn.intelliexam.paper.Blueprint.*;

/** 每次保存都生成新稿，旧版本整卷只读，发布只允许从最新草稿转换一次。 */
@Service
public class PaperWriter {
    public record Line(long versionId,BigDecimal points){}
    public record Section(String title,List<Line> items){}
    public record Manual(long courseId,String title,int minutes,BigDecimal total,List<Section> sections,
                         Integer expectedVersion,Long sourceVersionId){}
    public record Generate(long courseId,String title,int minutes,Blueprint rule,Long seed,Boolean pair,
                           Quality.Optimization optimization){
        public Generate { optimization=optimization==null?Quality.Optimization.defaults():optimization; }
    }
    public record Solution(String algorithm,long seed,List<Seat> seats,Examiner.Report verification,
                           Map<String,Object> diagnostics){}
    private final Db db;
    private final CourseAccess access;
    private final Audit audit;
    private final Json json;
    public PaperWriter(Db db,CourseAccess access,Audit audit,Json json){
        this.db=db;this.access=access;this.audit=audit;this.json=json;
    }
    static String title(String text){
        require(text!=null&&!text.isBlank()&&text.strip().length()<=160,"试卷或分区标题须为 1 至 160 字");
        return text.strip();
    }
    @Transactional
    public Row save(Long id,Manual m){return write(id,m,Map.of(),false);}

    private Row write(Long id,Manual m,Map<Long,Long> quota,boolean latest){
        Actor.require("paper.manage");access.lock(m.courseId());
        String title=title(m.title());
        require(m.minutes()>0&&m.minutes()<=1440,"建议时长为 1 至 1440 分钟");
        require(m.sections()!=null&&!m.sections().isEmpty()&&m.sections().size()<=100,"请设置 1 至 100 个分区");
        Set<Long> versions=new LinkedHashSet<>();
        long sum=0;
        for(var s:m.sections()){
            require(s!=null&&s.items()!=null&&!s.items().isEmpty(),"每个分区都要有题目");
            title(s.title());
            for(var line:s.items()){
                require(line!=null&&versions.add(line.versionId()),"请勿重复选题");
                int points=cents(line.points());
                require(points<=1000000,"单题分值不能超过一万");
                sum+=points;
            }
        }
        require(versions.size()<=500&&sum==cents(m.total()),"试卷超过 500 题或总分与各题之和不符");
        if(m.sourceVersionId()!=null)db.one("""
            select v.id from paper_version v join paper p on p.id=v.paper_id where v.id=? and p.course_id=?
            """,m.sourceVersionId(),m.courseId());
        int version=1;
        long user=Actor.userId();
        if(id==null){
            id=db.insert("insert into paper(course_id,latest_version,created_by) values(?,1,?)",m.courseId(),user);
        }else{
            var original=db.one("select latest_version from paper where id=? and course_id=? and archived=0 for update",id,m.courseId());
            if(!Objects.equals(original.num("latestVersion"),m.expectedVersion()))throw Problem.conflict("试卷已变更，请刷新");
            version=original.num("latestVersion")+1;
            db.update("update paper set latest_version=? where id=?",version,id);
        }
        var params=new ArrayList<Object>();params.add(m.courseId());params.addAll(versions);
        var rows=db.list("""
            select v.id,q.id as question_id,q.latest_version,v.version from question_version v
            join question q on v.question_id=q.id join question_bank b on b.id=q.bank_id
            where q.archived=0 and v.review_status='APPROVED' and b.course_id=? and v.id in (
            """+String.join(",",Collections.nCopies(versions.size(),"?"))+") order by q.id for share",params.toArray());
        if(rows.size()!=versions.size())throw Problem.conflict("存在未审核、已归档或不可用的题目，请重新选题");
        Map<Long,Long> originals=new HashMap<>();
        for(var row:rows){
            if(latest&&row.num("latestVersion")!=row.num("version"))throw Problem.conflict("题库已更新，请重新生成");
            originals.put(row.id(),row.id("questionId"));
        }
        require(new HashSet<>(originals.values()).size()==versions.size(),"同一原题的不同版本不能重复入卷");
        long vid=db.insert("""
            insert into paper_version(paper_id,version,title,minutes,question_count,total,created_by,source_version_id)
            values(?,?,?,?,?,?,?,?)
            """,id,version,title,m.minutes(),versions.size(),m.total(),user,m.sourceVersionId());
        int position=0;
        List<Object[]> batch=new ArrayList<>();
        for(var s:m.sections()){
            long section=db.insert("insert into paper_section(paper_version_id,title,sort_no) values(?,?,?)",vid,s.title().strip(),++position);
            int sort=0;
            for(var line:s.items()){
                batch.add(new Object[]{vid,section,line.versionId(),originals.get(line.versionId()),++sort,line.points(),quota.get(line.versionId())});
            }
        }
        db.batch("""
            insert into paper_question(paper_version_id,section_id,question_version_id,question_id,sort_no,points,credit_point_id)
            values(?,?,?,?,?,?,?)
            """,batch);
        audit.record("PAPER_SAVE",id,"版本 "+version+"，题量 "+versions.size());
        return new Row().with("id",id.toString()).with("versionId",String.valueOf(vid)).with("version",version);
    }

    @Transactional
    public Row generated(Generate request,List<Item> inventory,Solution first,Solution second){
        String snapshot=json.write(inventory);
        var a=fromSolution(request,first,second==null?"":" A",snapshot,null,null);
        if(second!=null){
            var left=first.seats().stream().map(s->s.item().questionId()).toList();
            var right=second.seats().stream().map(s->s.item().questionId()).toList();
            var common=new LinkedHashSet<>(left);common.retainAll(right);
            var diff=Map.<String,Object>of("overlap",Examiner.overlap(left,right),"common",common.stream().map(String::valueOf).toList());
            var b=fromSolution(request,second," B",snapshot,a.id("versionId"),diff);
            db.update("update paper_rule set compared_version_id=?,report_json=json_set(report_json,'$.comparison',cast(? as json)) where paper_version_id=?",
                b.id("versionId"),json.write(diff),a.id("versionId"));
            a.put("alternate",b);a.put("comparison",diff);
        }
        return a;
    }

    private Row fromSolution(Generate request,Solution result,String suffix,String snapshot,Long compared,Map<String,Object> difference){
        Map<Long,Long> credits=new HashMap<>();
        List<Section> sections=new ArrayList<>();
        for(var band:request.rule().bands()){
            List<Line> lines=new ArrayList<>();
            for(var seat:result.seats())if(seat.item().kind().equals(band.kind())){
                lines.add(new Line(seat.item().versionId(),seat.points()));
                if(seat.credit()!=null)credits.put(seat.item().versionId(),seat.credit());
            }
            sections.add(new Section(NAMES.get(band.kind())+"题",lines));
        }
        var response=write(null,new Manual(request.courseId(),title(request.title())+suffix,request.minutes(),
            request.rule().total(),sections,null,null),credits,true);
        Map<String,Object> report=new LinkedHashMap<>(result.diagnostics());
        report.put("verification",result.verification());
        if(difference!=null)report.put("comparison",difference);
        db.update("""
            insert into paper_rule(paper_version_id,algorithm,seed,rule_json,candidates_json,report_json,compared_version_id)
            values(?,?,?,?,?,?,?)
            """,response.id("versionId"),result.algorithm(),result.seed(),json.write(request.rule()),snapshot,json.write(report),compared);
        return response.with("report",report).with("seed",String.valueOf(result.seed()));
    }

    @Transactional
    public void publish(long id,long vid){
        Actor.require("paper.manage");
        var h=db.one("select course_id from paper where id=?",id);
        access.lock(h.id("courseId"));
        var version=db.one("""
            select v.id,v.state,v.question_count,v.total from paper p join paper_version v on v.paper_id=p.id
            where p.id=? and p.latest_version=v.version and p.archived=0 for update
            """,id);
        if(vid!=version.id()||!"DRAFT".equals(version.str("state")))throw Problem.conflict("仅可发布最新草稿");
        var valid=db.one("""
            select count(*) n,sum(p.points) total from paper_question p join question q on q.id=p.question_id
            join question_version v on v.id=p.question_version_id and v.question_id=q.id
            where p.paper_version_id=? and q.archived=0 and v.review_status='APPROVED'
            """,vid);
        if(valid.num("n")!=version.num("questionCount")||valid.decimal("total").compareTo(version.decimal("total"))!=0)
            throw Problem.conflict("题目已归档或分值变化，请修订后发布");
        db.update("update paper_version set state='PUBLISHED',published_by=?,published_at=utc_timestamp(3) where id=?",Actor.userId(),vid);
        int used=db.update("""
            update question q join paper_question p on p.question_id=q.id set q.exposure=q.exposure+1,q.last_used_at=utc_timestamp(3)
            where p.paper_version_id=? and q.archived=0
            """,vid);
        if(used!=version.num("questionCount"))throw Problem.conflict("发布期间题库变更，请检查");
        audit.record("PAPER_PUBLISH",vid,"冻结试卷 "+id);
    }
}
