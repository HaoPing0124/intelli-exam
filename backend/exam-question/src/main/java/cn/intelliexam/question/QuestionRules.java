package cn.intelliexam.question;

import cn.intelliexam.common.Crypto;
import cn.intelliexam.common.Problem;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.jsoup.nodes.Document;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import static cn.intelliexam.common.Problem.require;
import static cn.intelliexam.question.QuestionInput.*;

public final class QuestionRules {
    private static final Safelist SAFE=Safelist.none().addTags("p","br","pre","code","b","i","em","strong",
        "u","ol","ul","li","blockquote","s","sup","sub","h2","h3","h4","hr","span");
    public static final Set<String> KINDS=Set.of("SINGLE","MULTIPLE","TRUE_FALSE","SHORT","FILL");
    public static final Set<String> LEVELS=Set.of("EASY","MEDIUM","HARD");
    private QuestionRules(){}

    public static String html(String value,int max) {
        String safe=Jsoup.clean(text(value,max),"",SAFE,new Document.OutputSettings().prettyPrint(false));
        require(safe.length()<=max,"富文本长度超过限制");
        return safe;
    }
    public static String text(String value,int max){
        String clean=Objects.toString(value,"").strip();
        require(clean.length()<=max,"字段长度不能超过 "+max+" 个字符");
        return clean;
    }
    public static String fingerprint(String safe){
        return Crypto.digest(Normalizer.normalize(Jsoup.parse(safe).text(),Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT).replaceAll("\\s+",""));
    }
    private static void id(String value){
        require(value!=null&&value.matches("[a-zA-Z0-9_-]{1,40}"),"选项或采分点 ID 无效");
    }
    private static void score(BigDecimal score){
        require(score!=null&&score.signum()>0&&score.scale()<=2&&score.compareTo(BigDecimal.valueOf(10000))<=0,
            "分值应为正数，最多两位小数且不超过 10000");
    }
    private static List<Long> ids(List<Long> list,int max) {
        if(list==null)return List.of();
        require(list.size()<=max && list.stream().allMatch(i->i!=null&&i>0)
            && new HashSet<>(list).size()==list.size(),"关联项有重复、缺失或超出数量限制");
        return List.copyOf(list);
    }
    public static QuestionInput validate(QuestionInput q) {
        require(q!=null&&q.bankId()>0,"请选择题库");
        require(q.kind()!=null&&KINDS.contains(q.kind()),"题型无效");
        require(q.difficulty()!=null&&LEVELS.contains(q.difficulty()),"难度无效");
        score(q.points());
        String stem=html(q.stem(),15000);
        require(!Jsoup.parse(stem).text().isBlank(),"题干不能为空");
        List<Choice> options=new ArrayList<>();
        Set<String> keys=new HashSet<>(),labels=new HashSet<>();
        List<String> correct=q.correct()==null?List.of():q.correct();
        var rubrics=q.rubric()==null?List.<Criterion>of():q.rubric();
        var reference=text(q.referenceText(),12000);
        if(q.kind().equals("SHORT")||q.kind().equals("FILL")){
            require(q.options()==null||q.options().isEmpty(),"非选择题不应有选项");
            require(!reference.isBlank(),"请填写参考答案");
            if(q.kind().equals("SHORT")){
                require(correct.isEmpty()&&!rubrics.isEmpty()&&rubrics.size()<=30,"简答题须设置独立采分点");
                BigDecimal sum=BigDecimal.ZERO;
                for(var r:rubrics){
                    require(r!=null,"采分点缺失");
                    id(r.id());score(r.points());
                    require(keys.add(r.id())&&!text(r.label(),600).isBlank(),"采分点名称为空或编号重复");
                    text(r.equivalents(),1000);text(r.deduction(),500);
                    if(r.maxDeduction()!=null)require(r.maxDeduction().signum()>=0&&r.maxDeduction().scale()<=2
                        &&r.maxDeduction().compareTo(r.points())<=0,"扣分上限越界");
                    sum=sum.add(r.points());
                }
                require(sum.compareTo(q.points())==0,"采分点分值之和必须等于题目满分");
            }else{
                require(rubrics.isEmpty()&&!correct.isEmpty()&&correct.size()<=20&&correct.stream()
                    .allMatch(s->!text(s,300).isBlank()),"填空题须按顺序设置每空答案");
            }
        } else {
            require(rubrics.isEmpty(),"客观题不能设置简答评分表");
            require(q.options()!=null&&q.options().size()>=2&&q.options().size()<=12,"选项数量应为 2 至 12");
            for(Choice o:q.options()){
                require(o!=null,"选项缺失");
                id(o.id());
                String content=text(o.content(),3000);
                require(!content.isBlank()&&labels.add(content)&&keys.add(o.id()),"选项为空、内容或 ID 重复");
                options.add(new Choice(o.id(),content));
            }
            if(q.kind().equals("TRUE_FALSE"))require(keys.equals(Set.of("T","F")),"判断题只能使用 T 和 F");
            require(keys.containsAll(correct)&&correct.size()==new HashSet<>(correct).size(),"答案重复或不属于选项");
            require(q.kind().equals("MULTIPLE")?correct.size()>=2:correct.size()==1,"单选和判断仅一个正确答案，多选至少两个");
        }
        if(Boolean.TRUE.equals(q.partialCredit())&&!q.kind().equals("MULTIPLE"))
            throw Problem.bad("只有多选题可启用按比例计分");
        String external=text(q.externalNo(),80);
        return new QuestionInput(q.bankId(),external.isBlank()?null:external,q.kind(),stem,q.difficulty(),q.points(),
            options,List.copyOf(correct),reference,html(q.explanation(),15000),Boolean.TRUE.equals(q.partialCredit()),rubrics,
            text(q.source(),500),ids(q.pointIds(),30),ids(q.fileIds(),10),q.expectedVersion());
    }
}
