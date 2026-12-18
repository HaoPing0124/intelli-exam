package cn.intelliexam.paper;

import java.util.*;
import static cn.intelliexam.common.Problem.require;
import static cn.intelliexam.paper.Blueprint.*;

/** 相同候选快照上的评分器。五个向量的顺序固定，分布末项为目标以外的分值。 */
public final class Quality {
    public enum Method { RULE, RANDOM, GENETIC }
    public record Target(long pointId,int share){}
    public record Optimization(Method algorithm,List<Integer> difficulty,List<Target> targets,List<Integer> weights,
                               boolean avoidLast,Integer population,Integer generations,Integer patience){
        public Optimization {
            algorithm=algorithm==null?Method.RULE:algorithm;
            difficulty=difficulty==null?List.of():difficulty;
            targets=targets==null?List.of():targets;
            weights=weights==null?List.of(45,25,15,10,5):weights;
            population=population==null?24:population;
            generations=generations==null?40:generations;
            patience=patience==null?8:patience;
        }
        public static Optimization defaults(){return new Optimization(null,null,null,null,false,null,null,null);}
        void validate(Blueprint rule){
            require(population>=2&&population<=100&&generations>=1&&generations<=200&&patience>=1&&patience<=200,
                "种群范围 2 至 100，代数和停滞上限范围 1 至 200");
            require(weights.size()==5&&weights.stream().allMatch(i->i!=null&&i>=0&&i<=10000),
                "请为五项指标分别设置 0 至 10000 的整数权重");
            if(!difficulty.isEmpty()){
                require(rule.ratios().isEmpty(),"已指定难度硬约束，不能再设置软比例");
                require(difficulty.size()==3&&difficulty.stream().allMatch(i->i!=null&&i>=0&&i<=100)
                    &&difficulty.stream().mapToInt(i->i).sum()==100,"难度软目标应为三个非负整数，合计 100%");
            }
            require(targets.size()<=50,"最多设置 50 个目标知识点");
            Set<Long> ids=new HashSet<>();
            for(var t:targets)require(t!=null&&t.pointId()>0&&ids.add(t.pointId())&&t.share()>0&&t.share()<=10000,
                "请检查目标知识点是否重复、份额是否为 1 至 10000 的整数");
        }
    }
    public record Metric(String name,List<Double> actual,List<Double> target,double loss,double weight,String excluded){}
    public record Breakdown(double loss,List<Metric> metrics){}

    private final Blueprint rule;
    private final Set<Long> previous;
    private final Map<Integer,Double> percentile=new HashMap<>();
    private final Map<Long,Integer> points=new HashMap<>();
    private final List<Double> expectedDifficulty,expectedScores;
    private final String[] excluded=new String[5];
    private final double[] weights=new double[5];
    private final int active;

    Quality(Blueprint rule,Optimization options,List<Item> eligible,Set<Long> previous){
        this.rule=rule;
        this.previous=previous;
        int[] exposure=eligible.stream().mapToInt(Item::exposure).sorted().toArray();
        for(int i=0,j;i<exposure.length;i=j){
            j=i+1;
            while(j<exposure.length&&exposure[j]==exposure[i])j++;
            percentile.put(exposure[i],(i+j-1.0)/(2*Math.max(1,exposure.length-1)));
        }
        if(exposure.length==0||exposure[exposure.length-1]==0)excluded[3]="无曝光历史";
        else if(percentile.size()==1)excluded[3]="曝光相同";
        Set<Long> mandatory=Set.copyOf(rule.include());
        if(previous.isEmpty())excluded[4]="无参照卷";
        else if(Collections.disjoint(previous,eligible.stream().map(Item::questionId).toList()))excluded[4]="无重合候选";
        else if(eligible.stream().filter(item->!mandatory.contains(item.questionId()))
            .map(item->previous.contains(item.questionId())).distinct().count()<=1)
            excluded[4]="必选题与候选范围锁定重复率";
        if(!rule.ratios().isEmpty()){
            int units="COUNT".equals(rule.basis())?rule.length():cents(rule.total());
            expectedDifficulty=Arrays.stream(rule.targets()).mapToObj(n->(double)n/units).toList();
            excluded[0]="难度已锁定";
        }else{
            expectedDifficulty=options.difficulty().stream().map(n->n/100.0).toList();
            if(expectedDifficulty.isEmpty())excluded[0]="未设软目标";
            else if(rule.bands().stream().allMatch(b->b.minimum().stream().mapToInt(i->i).sum()==b.count()))
                excluded[0]="难度下限已锁定";
        }
        int shares=options.targets().stream().mapToInt(Target::share).sum();
        expectedScores=new ArrayList<>();
        for(var t:options.targets()){
            points.put(t.pointId(),points.size());
            expectedScores.add((double)t.share()/shares);
        }
        expectedScores.add(0.0);
        if(points.isEmpty())excluded[1]=excluded[2]="未设目标知识点";
        else{
            var guaranteed=new HashSet<Long>();
            for(var q:rule.quotas())guaranteed.add(q.pointId());
            for(var item:eligible)if(mandatory.contains(item.questionId()))guaranteed.addAll(item.tags());
            if(guaranteed.containsAll(points.keySet()))excluded[1]="硬配额和必选题保证覆盖";
        }
        if(rule.include().size()==rule.length()||eligible.size()==rule.length())Arrays.fill(excluded,"题目固定");
        int sum=0;
        for(int i=0;i<5;i++)if(excluded[i]==null)sum+=options.weights().get(i);
        require(sum>0||Arrays.stream(excluded).allMatch(Objects::nonNull),"至少一项可用指标的权重应大于零");
        active=sum;
        for(int i=0;i<5;i++)if(excluded[i]==null){
            weights[i]=(double)options.weights().get(i)/sum;
            if(weights[i]==0)excluded[i]="权重为零";
        }
    }

    boolean fixed(){return active==0;}
    static double distance(List<Double> actual,List<Double> target){
        double delta=0;
        for(int i=0;i<target.size();i++)delta+=Math.abs(actual.get(i)-target.get(i));
        return Math.min(1,delta/2);
    }
    private Metric metric(int index,String label,List<Double> actual,List<Double> target,double loss){
        return new Metric(label,actual,target,loss,weights[index],excluded[index]);
    }

    Breakdown evaluate(List<Seat> seats,Examiner.Report verified){
        boolean count="COUNT".equals(rule.basis());
        double total=cents(rule.total());
        var difficulty=(count?verified.difficultyCounts():verified.difficultyCents()).stream()
            .map(i->i/(count?seats.size():total)).toList();
        double exposure=0;
        int common=0;
        double[] scores=new double[points.size()+1];
        for(var seat:seats){
            var item=seat.item();
            exposure+=percentile.get(item.exposure());
            if(previous.contains(item.questionId()))common++;
            // 标签可同时覆盖，但单题分值仅在命中的目标间均分。硬配额归属由 Examiner 另行验证。
            var hits=item.tags().stream().filter(points::containsKey).sorted().toList();
            double value=cents(seat.points())/total;
            if(hits.isEmpty())scores[points.size()]+=value;
            for(long id:hits)scores[points.get(id)]+=value/hits.size();
        }
        int covered=0;
        for(int i=0;i<points.size();i++)if(scores[i]>0)covered++;
        var actualScores=Arrays.stream(scores).boxed().toList();
        double missing=points.isEmpty()?0:1-(double)covered/points.size();
        exposure/=seats.size();
        double overlap=previous.isEmpty()?0:(double)common/Math.min(previous.size(),seats.size());
        var metrics=List.of(
            metric(0,"难度",difficulty,expectedDifficulty,distance(difficulty,expectedDifficulty)),
            metric(1,"覆盖数",List.of((double)covered),List.of((double)points.size()),missing),
            metric(2,"知识点分值",actualScores,expectedScores,points.isEmpty()?0:distance(actualScores,expectedScores)),
            metric(3,"曝光百分位",List.of(exposure),List.of(0.0),exposure),
            metric(4,"重复率",List.of(overlap),List.of(0.0),overlap));
        return new Breakdown(metrics.stream().mapToDouble(m->m.loss()*m.weight()).sum(),metrics);
    }
}
