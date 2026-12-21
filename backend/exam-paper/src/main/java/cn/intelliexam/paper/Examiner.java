package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import java.util.*;
import static cn.intelliexam.paper.Blueprint.*;

/** 独立遍历真实候选快照和最终席位。求解器、随机基线、遗传优化都必须经过此关。 */
public final class Examiner {
    private Examiner(){}
    public record Report(int count,java.math.BigDecimal total,List<Integer> difficultyCounts,
                         List<Integer> difficultyCents,Map<Long,Integer> credits,boolean valid){}
    private static void check(boolean ok,String why){
        if(!ok)throw new Problem(422,"PAPER_VERIFICATION_FAILED","独立验卷失败，"+why);
    }
    public static Report verify(Blueprint rule,Map<Long,Item> allowed,List<Seat> seats){
        var bands=rule.validate();
        var originals=new HashSet<Long>();
        var counts=new HashMap<String,int[]>();
        var quota=new HashMap<Long,Quota>();
        var credits=new TreeMap<Long,Integer>();
        for(var q:rule.quotas())quota.put(q.pointId(),q);
        int[] difficulty=new int[3],points=new int[3];
        var excluded=new HashSet<>(rule.exclude());
        int total=0;
        for(Seat seat:seats){
            var item=seat.item();
            check(item.equals(allowed.get(item.questionId()))&&!item.recent()&&!excluded.contains(item.questionId()),"版本不在可用范围");
            check(originals.add(item.questionId()),"同一原题重复");
            Band band=bands.get(item.kind());
            check(band!=null&&band.points().compareTo(seat.points())==0,"题型或分值不符");
            int index=LEVELS.indexOf(item.level());
            check(index>=0,"难度无效");
            counts.computeIfAbsent(item.kind(),k->new int[3])[index]++;
            difficulty[index]++;
            points[index]+=cents(seat.points());
            total+=cents(seat.points());
            if(seat.credit()!=null){
                var q=quota.get(seat.credit());
                check(q!=null&&item.tags().contains(seat.credit()),"错误的知识点配额归属");
                credits.merge(seat.credit(),q.cost(band),Integer::sum);
            }
        }
        check(originals.containsAll(rule.include()),"缺失必选题");
        check(total==cents(rule.total()),"总分偏差");
        for(var b:bands.values()){
            var actual=counts.getOrDefault(b.kind(),new int[3]);
            check(Arrays.stream(actual).sum()==b.count(),"题型数量偏差");
            for(int i=0;i<3;i++)check(actual[i]>=b.minimum().get(i),"题型难度下限未满足");
        }
        if(!rule.ratios().isEmpty())
            check(Arrays.equals(rule.targets(),rule.basis().equals("COUNT")?difficulty:points),"难度比例偏差");
        for(var q:rule.quotas())check(credits.getOrDefault(q.pointId(),0)>=q.units(),"知识点配额未满足");
        return new Report(seats.size(),rule.total(),Arrays.stream(difficulty).boxed().toList(),
            Arrays.stream(points).boxed().toList(),credits,true);
    }
    public static double overlap(Collection<Long> a,Collection<Long> b){
        var intersection=new HashSet<>(a);
        intersection.retainAll(new HashSet<>(b));
        int denominator=Math.min(a.size(),b.size());
        return denominator==0?0:(double)intersection.size()/denominator;
    }
}
