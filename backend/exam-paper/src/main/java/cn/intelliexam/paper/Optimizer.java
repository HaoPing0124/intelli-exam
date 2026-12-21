package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import java.util.*;
import static cn.intelliexam.paper.Blueprint.*;
import static cn.intelliexam.paper.Quality.*;

/** 每次求解持有独立的随机源和有序候选索引。所有方法共用验卷器与质量口径。 */
final class Optimizer {
    static final String GENETIC_VERSION="genetic-1", RANDOM_VERSION="random-1";
    private final Blueprint rule;
    private final Optimization options;
    private final Map<Long,Item> indexed;
    private final List<Item> candidates;
    private final Quality quality;
    private final Set<Long> mandatory;
    private final Random random;
    private final long until;
    private Individual best;
    private int generations,attempts,discarded,repairs;

    private record Individual(List<Seat> seats,Examiner.Report report,Breakdown quality){
        double loss(){return quality.loss();}
    }
    private record Pool(String kind,String level,Long credit){}
    private record Slot(Seat template,List<Item> variants,List<Item> repair){}

    private Optimizer(Blueprint rule,Optimization options,List<Item> inventory,long seed,Set<Long> avoid,long until){
        this.rule=rule;
        this.options=options;
        this.until=until;
        random=new Random(seed);
        var bands=rule.validate();
        options.validate(rule);
        indexed=Assembly.index(inventory);
        mandatory=Set.copyOf(rule.include());
        var excluded=Set.copyOf(rule.exclude());
        candidates=indexed.values().stream()
            .filter(i->bands.containsKey(i.kind())&&!i.recent()&&!excluded.contains(i.questionId())).toList();
        quality=new Quality(rule,options,candidates,avoid);
    }

    static PaperWriter.Solution solve(Blueprint rule,Optimization options,List<Item> inventory,long seed,
                                      Set<Long> avoid,long until){
        long started=System.nanoTime();
        var run=new Optimizer(rule,options,inventory,seed,avoid,until);
        String version,stop;
        long nodes=0;
        if(options.algorithm()==Method.RANDOM){
            version=RANDOM_VERSION;
            run.best=run.evaluate(run.draw());
            stop="RANDOM";
        }else{
            var baseline=Assembly.solve(rule,inventory,seed,avoid,until);
            nodes=baseline.nodes();
            run.best=run.evaluate(baseline.seats());
            version=Assembly.VERSION;
            stop="RULE";
            if(options.algorithm()==Method.GENETIC){
                version=GENETIC_VERSION;
                stop=run.evolve();
            }
        }
        var best=run.best;
        var diagnostics=new LinkedHashMap<String,Object>();
        diagnostics.put("nodes",nodes);
        diagnostics.put("optimization",options);
        diagnostics.put("reference",avoid.stream().sorted().map(String::valueOf).toList());
        diagnostics.put("quality",best.quality());
        diagnostics.put("stop",run.expired()?"TIMEOUT":stop);
        diagnostics.put("generations",run.generations);
        diagnostics.put("attempts",run.attempts);
        diagnostics.put("repairs",run.repairs);
        diagnostics.put("discarded",run.discarded);
        diagnostics.put("millis",(System.nanoTime()-started)/1_000_000);
        return new PaperWriter.Solution(version,seed,best.seats(),best.report(),diagnostics);
    }

    private boolean expired(){return System.nanoTime()>=until||Thread.currentThread().isInterrupted();}

    private Individual evaluate(List<Seat> seats){
        var report=Examiner.verify(rule,indexed,seats);
        return new Individual(List.copyOf(seats),report,quality.evaluate(seats,report));
    }

    /** 随机基线只抽一次，按题型无放回，优先必选，贪心分配配额。验卷失败直接计失败。 */
    private List<Seat> draw(){
        var seats=new ArrayList<Seat>();
        var outstanding=new LinkedHashMap<Quota,Integer>();
        for(var q:rule.quotas())outstanding.put(q,q.units());
        for(var b:rule.bands()){
            if(expired())throw new Problem(422,"PAPER_SEARCH_TIMEOUT","搜索未完成，请重试");
            var pool=new ArrayList<>(candidates.stream().filter(i->i.kind().equals(b.kind())).toList());
            Collections.shuffle(pool,random);
            pool.sort(Comparator.comparing(i->!mandatory.contains(i.questionId())));
            for(var item:pool.subList(0,Math.min(pool.size(),b.count()))){
                Long credit=null;
                for(var entry:outstanding.entrySet()){
                    var q=entry.getKey();
                    if(entry.getValue()>0&&item.tags().contains(q.pointId())){
                        credit=q.pointId();
                        entry.setValue(entry.getValue()-q.cost(b));
                        break;
                    }
                }
                seats.add(new Seat(item,b.points(),credit));
            }
        }
        return seats;
    }

    /** 配额槽继承合法基线的单一归属。锁定硬比例或题型下限所需的难度，其余槽可跨难度。 */
    private List<Slot> slots(){
        Map<Pool,List<Item>> pools=new HashMap<>();
        var bands=rule.validate();
        var quotas=new HashSet<Long>();
        for(var q:rule.quotas())quotas.add(q.pointId());
        for(var i:candidates)if(!mandatory.contains(i.questionId())){
            if(expired())return List.of();
            for(String level:new String[]{null,i.level()}){
                pools.computeIfAbsent(new Pool(i.kind(),level,null),k->new ArrayList<>()).add(i);
                for(long tag:i.tags())if(quotas.contains(tag))
                    pools.computeIfAbsent(new Pool(i.kind(),level,tag),k->new ArrayList<>()).add(i);
            }
        }
        Map<String,int[]> counts=new HashMap<>();
        for(var b:bands.values())counts.put(b.kind(),new int[3]);
        for(var seat:best.seats())if(mandatory.contains(seat.item().questionId()))
            counts.get(seat.item().kind())[LEVELS.indexOf(seat.item().level())]++;
        var result=new ArrayList<Slot>();
        for(var seat:best.seats()){
            var i=seat.item();
            if(mandatory.contains(i.questionId())){
                result.add(new Slot(seat,List.of(),List.of()));
                continue;
            }
            int level=LEVELS.indexOf(i.level());
            boolean lock=!rule.ratios().isEmpty()||counts.get(i.kind())[level]++<bands.get(i.kind()).minimum().get(level);
            var key=new Pool(i.kind(),lock?i.level():null,seat.credit());
            result.add(new Slot(seat,pools.get(new Pool(i.kind(),key.level(),null)),pools.get(key)));
        }
        return result;
    }

    /** 同位置均匀交叉。变异只从同题型同分值的版本池抽取。 */
    private Individual child(List<Slot> slots,Individual a,Individual b){
        attempts++;
        var used=new HashSet<Long>();
        var seats=new ArrayList<Seat>();
        int mutate=random.nextInt(slots.size());
        for(int i=0;i<slots.size();i++){
            var slot=slots.get(i);
            var variants=slot.variants();
            var item=(random.nextBoolean()?a:b).seats().get(i).item();
            if(!variants.isEmpty()&&(i==mutate||random.nextDouble()<0.12))
                item=variants.get(random.nextInt(variants.size()));
            Long credit=slot.template().credit();
            if((credit!=null&&!item.tags().contains(credit))||!used.add(item.questionId())){
                repairs++;
                var pool=slot.repair();
                // 先试父代基因，再从同一配额池有界补位。失败的子代不进入种群。
                item=a.seats().get(i).item();
                if(!used.add(item.questionId())){
                    int start=random.nextInt(pool.size());
                    item=null;
                    for(int j=0;j<Math.min(32,pool.size());j++){
                        var other=pool.get((start+j)%pool.size());
                        if(used.add(other.questionId())){item=other;break;}
                    }
                    if(item==null){discarded++;return null;}
                }
            }
            seats.add(new Seat(item,slot.template().points(),slot.template().credit()));
        }
        return evaluate(seats);
    }

    private Individual tournament(List<Individual> population){
        Individual first=population.get(random.nextInt(population.size()));
        Individual second=population.get(random.nextInt(population.size()));
        return first.loss()<=second.loss()?first:second;
    }

    private String evolve(){
        if(quality.fixed())return "FIXED";
        var slots=slots();
        var baseline=best;
        var population=new ArrayList<Individual>();
        population.add(best);
        var original=new HashSet<>(best.seats().stream().map(s->s.item().questionId()).toList());
        for(int i=0;i<options.population()*4&&population.size()<options.population();i++){
            if(expired())return "TIMEOUT";
            var trial=child(slots,baseline,baseline);
            if(trial==null||trial.seats().stream().allMatch(s->original.contains(s.item().questionId())))continue;
            population.add(trial);
            if(trial.loss()<best.loss())best=trial;
        }
        if(population.size()==1)return "NO_DIVERSITY";
        int stalled=0;
        while(generations<options.generations()){
            var elite=best;
            var next=new ArrayList<Individual>();
            next.add(elite);
            for(int i=1;i<options.population();i++){
                if(expired())return "TIMEOUT";
                var trial=child(slots,tournament(population),tournament(population));
                if(trial==null)continue;
                next.add(trial);
                if(trial.loss()<best.loss())best=trial;
            }
            generations++;
            stalled=best.loss()<elite.loss()?0:stalled+1;
            if(stalled>=options.patience())return "STAGNATION";
            population=next;
        }
        return "GENERATIONS";
    }
}
