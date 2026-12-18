package cn.intelliexam.paper;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import cn.intelliexam.common.Problem;
import org.chocosolver.solver.Model;
import org.chocosolver.solver.variables.IntVar;
import org.chocosolver.solver.search.strategy.Search;
import static cn.intelliexam.paper.Blueprint.*;

/** 只为硬约束等价的题目建一个数量变量，避免直接为题库每道题建立搜索节点。 */
public final class Assembly {
    public static final String VERSION="strata-choco-1";
    public record Result(List<Seat> seats,Examiner.Report verification,long nodes,long millis){}
    private record Key(String kind,int difficulty,List<Long> tags,boolean repeated){}
    private record Pool(Key key,Band band,List<Item> items,IntVar take,Map<Long,IntVar> credits){}
    private Assembly(){}

    public static Map<Long,Item> index(List<Item> source){
        Map<Long,Item> map=new LinkedHashMap<>();
        source.stream().sorted(Comparator.comparingLong(Item::questionId)
            .thenComparing(Comparator.comparingLong(Item::versionId).reversed()))
            .forEach(item->map.putIfAbsent(item.questionId(),item));
        return map;
    }
    private static Problem timeout(){
        return new Problem(422,"PAPER_SEARCH_TIMEOUT","搜索预算已耗尽，尚不能判定无解。请重试或拆分配额。",
            Map.of("reason","TIMEOUT"));
    }
    private static void checkBudget(long until){
        if(System.nanoTime()>=until||Thread.currentThread().isInterrupted())throw timeout();
    }
    private static void enough(String what,int need,int n){
        if(n<need)throw failure("INSUFFICIENT",what+"要求 "+need+" 道，只有 "+n+" 道，缺 "+(need-n)+" 道");
    }
    private static int count(List<Item> items,Predicate<Item> condition){
        return (int)items.stream().filter(condition).count();
    }
    private static IntVar[] vars(List<Pool> options,Predicate<Pool> predicate){
        return options.stream().filter(predicate).map(Pool::take).toArray(IntVar[]::new);
    }
    public static Result solve(Blueprint rule,List<Item> inventory,long seed,Set<Long> avoid,long until){
        long started=System.nanoTime();
        Map<String,Band> bands=rule.validate();
        checkBudget(until);
        var indexed=index(inventory);
        var must=new HashSet<>(rule.include());
        var exclude=new HashSet<>(rule.exclude());
        var tags=rule.quotas().stream().map(Quota::pointId).collect(Collectors.toSet());
        var eligible=indexed.values().stream()
            .filter(i->bands.containsKey(i.kind())&&!i.recent()&&!exclude.contains(i.questionId())).toList();
        if(count(eligible,i->must.contains(i.questionId()))!=must.size())
            throw failure("INSUFFICIENT","必选题不在当前可用库存，请核对题型、近期使用、题库和审核状态");
        for(var b:bands.values()){
            var items=eligible.stream().filter(i->i.kind().equals(b.kind())).toList();
            consistent(count(items,i->must.contains(i.questionId()))<=b.count(),"必选"+NAMES.get(b.kind())+"超过计划题量");
            for(int j=0;j<3;j++){
                String level=LEVELS.get(j);
                enough(LABELS.get(j)+NAMES.get(b.kind()),b.minimum().get(j),count(items,i->level.equals(i.level())));
            }
            enough(NAMES.get(b.kind()),b.count(),items.size());
        }
        var target=rule.targets();
        for(int j=0;j<target.length;j++){
            String level=LEVELS.get(j);
            var items=eligible.stream().filter(i->level.equals(i.level())).toList();
            if("COUNT".equals(rule.basis()))enough(LABELS.get(j)+"题",target[j],items.size());
            long available=items.stream().mapToLong(i->rule.cost(bands.get(i.kind()))).sum();
            if(available<target[j])throw failure("INSUFFICIENT",LABELS.get(j)+"题可用分值不足，缺 "+(target[j]-available)/100.0+" 分");
        }
        Map<Key,List<Item>> groups=new LinkedHashMap<>();
        for(var item:eligible){
            var key=new Key(item.kind(),LEVELS.indexOf(item.level()),
                item.tags().stream().filter(tags::contains).sorted().toList(),avoid.contains(item.questionId()));
            groups.computeIfAbsent(key,k->new ArrayList<>()).add(item);
        }
        checkBudget(until);
        var random=new Random(seed);
        var model=new Model();
        List<Pool> pools=new ArrayList<>();
        for(var pair:groups.entrySet()){
            checkBudget(until);
            var key=pair.getKey();
            var items=pair.getValue();
            var band=bands.get(key.kind());
            // 同曝光题按固定种子洗牌。每个等价组的下界包含全部必选题。
            Collections.shuffle(items,random);
            items.sort(Comparator.<Item>comparingInt(i->must.contains(i.questionId())?0:1).thenComparingInt(Item::exposure));
            var take=model.intVar(count(items,i->must.contains(i.questionId())),Math.min(band.count(),items.size()));
            Map<Long,IntVar> assignment=new LinkedHashMap<>();
            for(long tag:key.tags())assignment.put(tag,model.intVar(0,take.getUB()));
            if(!assignment.isEmpty())model.sum(assignment.values().toArray(IntVar[]::new),"<=",take).post();
            pools.add(new Pool(key,band,items,take,assignment));
        }
        Collections.shuffle(pools,random);
        pools.sort(Comparator.comparing((Pool p)->p.key().repeated())
            .thenComparingInt(p->p.items().getFirst().exposure())
            .thenComparingInt(p->p.items().size()));
        for(var b:bands.values()){
            model.sum(vars(pools,p->p.band()==b),"=",b.count()).post();
            for(int i=0;i<3;i++){
                int level=i;
                if(b.minimum().get(i)>0)
                    model.sum(vars(pools,p->p.band()==b&&p.key().difficulty()==level),">=",b.minimum().get(i)).post();
            }
        }
        for(int i=0;i<target.length;i++){
            int level=i;
            var choices=pools.stream().filter(p->p.key().difficulty()==level).toList();
            if(!choices.isEmpty())model.scalar(vars(choices,p->true),choices.stream().mapToInt(p->rule.cost(p.band())).toArray(),"=",target[i]).post();
        }
        for(var q:rule.quotas()){
            var choices=pools.stream().filter(p->p.credits().containsKey(q.pointId())).toList();
            long max=choices.stream().mapToLong(p->(long)p.take().getUB()*q.cost(p.band())).sum();
            if(max<q.units())throw failure("INSUFFICIENT","知识点 #"+q.pointId()+" 库存不足，至少缺 "+
                (q.basis().equals("COUNT")?(q.units()-max)+" 道":(q.units()-max)/100.0+" 分"));
            model.scalar(choices.stream().map(p->p.credits().get(q.pointId())).toArray(IntVar[]::new),
                choices.stream().mapToInt(p->q.cost(p.band())).toArray(),">=",q.units()).post();
        }
        var solver=model.getSolver();
        var assignments=pools.stream().flatMap(p->p.credits().values().stream()).toArray(IntVar[]::new);
        var amounts=Search.inputOrderUBSearch(vars(pools,p->true));
        if(assignments.length==0)solver.setSearch(amounts);
        else solver.setSearch(amounts,Search.inputOrderLBSearch(assignments));
        solver.addStopCriterion(()->System.nanoTime()>=until||Thread.currentThread().isInterrupted()||solver.getNodeCount()>=100000);
        checkBudget(until);
        if(!solver.solve()){
            if(solver.isStopCriterionMet())throw timeout();
            throw failure("CONTRADICTION","联合约束矛盾，请检查难度配比、单题分值、必选题和多标签配额。每题只能抵扣一个知识点。");
        }
        List<Seat> seats=new ArrayList<>();
        for(var p:pools){
            var awarded=new ArrayDeque<Long>();
            p.credits().forEach((id,n)->awarded.addAll(Collections.nCopies(n.getValue(),id)));
            for(int i=0;i<p.take().getValue();i++)seats.add(new Seat(p.items().get(i),p.band().points(),awarded.poll()));
        }
        var order=new ArrayList<>(bands.keySet());
        seats.sort(Comparator.comparingInt(s->order.indexOf(s.item().kind())));
        var report=Examiner.verify(rule,indexed,seats);
        return new Result(List.copyOf(seats),report,solver.getNodeCount(),(System.nanoTime()-started)/1000000);
    }
}
