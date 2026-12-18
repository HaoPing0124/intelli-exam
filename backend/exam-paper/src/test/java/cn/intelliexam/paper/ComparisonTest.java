package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static cn.intelliexam.paper.AssemblyTest.*;
import static cn.intelliexam.paper.Blueprint.*;
import static cn.intelliexam.paper.Quality.*;
import static org.junit.jupiter.api.Assertions.*;

/** 通过 -Dr17.experiment=true 显式运行。每一个失败和超时均保留，便于复核分母和配对改善量。 */
@EnabledIfSystemProperty(named="r17.experiment",matches="true")
class ComparisonTest {
    private record Trial(String scenario,long seed,Method method,int budget,String stop,long micros,
                         Breakdown quality,int generations,String versions){
        boolean valid(){return quality!=null;}
        boolean timeout(){return stop.equals("TIMEOUT")||stop.equals("PAPER_SEARCH_TIMEOUT");}
        String row(){
            var losses=valid()?quality.metrics().stream().map(m->Double.toString(m.loss())).collect(Collectors.joining(",")):",,,,";
            return String.join(",",scenario,""+seed,method.name(),version(method),""+budget,stop,""+micros,""+valid(),""+generations,
                losses,valid()?Double.toString(quality.loss()):"",versions);
        }
    }
    private static final Set<Long> PREVIOUS=LongStream.rangeClosed(1,42).map(n->n*5).boxed().collect(Collectors.toSet());

    private static String version(Method method){
        return switch(method){
            case RULE -> Assembly.VERSION;
            case RANDOM -> Optimizer.RANDOM_VERSION;
            case GENETIC -> Optimizer.GENETIC_VERSION;
        };
    }

    private static Trial run(String scenario,Blueprint rule,List<Item> snapshot,long seed,Method method,int budget){
        var opt=new Optimization(method,rule.ratios().isEmpty()?List.of(30,50,20):List.of(),
            List.of(new Target(1,5),new Target(2,3),new Target(3,2)),null,true,16,20,5);
        long start=System.nanoTime();
        try{
            var solution=Optimizer.solve(rule,opt,snapshot,seed,PREVIOUS,start+budget*1_000_000L);
            long elapsed=(System.nanoTime()-start)/1000;
            var verified=Examiner.verify(rule,Assembly.index(snapshot),solution.seats());
            assertTrue(verified.valid());
            assertEquals(version(method),solution.algorithm());
            assertEquals(42,verified.count());
            var report=solution.diagnostics();
            return new Trial(scenario,seed,method,budget,(String)report.get("stop"),elapsed,
                (Breakdown)report.get("quality"),(int)report.get("generations"),
                solution.seats().stream().map(s->Long.toString(s.item().versionId())).collect(Collectors.joining(" ")));
        }catch(Problem problem){
            assertTrue(Set.of("PAPER_RULE_UNSATISFIED","PAPER_VERIFICATION_FAILED","PAPER_SEARCH_TIMEOUT").contains(problem.code()));
            return new Trial(scenario,seed,method,budget,problem.code(),(System.nanoTime()-start)/1000,null,0,"");
        }
    }

    private static double quantile(long[] sorted,double fraction){
        return sorted[(int)Math.ceil(sorted.length*fraction)-1]/1000.0;
    }
    private static String summarize(List<Trial> attempts,String group,Method method){
        var rows=attempts.stream().filter(t->t.method==method&&t.scenario.equals(group)).toList();
        var valid=rows.stream().filter(Trial::valid).toList();
        var times=rows.stream().mapToLong(Trial::micros).sorted().toArray();
        var differences=new DoubleSummaryStatistics();
        var metrics=new StringJoiner(",");
        for(int i=0;i<5;i++){
            int index=i;
            metrics.add(valid.isEmpty()?"":""+valid.stream().mapToDouble(t->t.quality.metrics().get(index).loss()).average().orElseThrow());
        }
        for(var row:valid){
            attempts.stream().filter(t->t.scenario.equals(group)&&t.method==Method.RULE&&t.seed==row.seed&&t.valid())
                .findFirst().ifPresent(base->{
                    if(method==Method.GENETIC)assertTrue(row.quality.loss()<=base.quality.loss());
                    differences.accept(base.quality.loss()-row.quality.loss());
                });
        }
        return String.join(",",group,method.name(),""+rows.size(),""+valid.size(),""+((double)valid.size()/rows.size()),
            ""+((double)rows.stream().filter(Trial::timeout).count()/rows.size()),""+quantile(times,0.5),""+quantile(times,0.95),
            metrics.toString(),valid.isEmpty()?"":""+valid.stream().mapToDouble(t->t.quality.loss()).average().orElseThrow(),
            ""+differences.getCount(),differences.getCount()==0?"":""+differences.getAverage());
    }
    @Test void compare() throws IOException{
        var stock=inventory().stream().map(i->new Item(i.questionId(),i.versionId(),i.kind(),i.level(),
            (int)(i.questionId()%9),switch((int)(i.questionId()%6)){
                case 0 -> Set.of(1L,2L);
                case 1 -> Set.of(1L);
                case 2,3 -> Set.of(2L);
                case 4 -> Set.of(3L);
                default -> Set.<Long>of();
            },false)).toList();
        var hard=sample();
        var soft=new Blueprint(hard.total(),hard.bands(),"COUNT",null,hard.quotas(),hard.include(),hard.exclude(),0,null);
        for(var method:Method.values())run("warmup",soft,stock,0,method,4000);
        var attempts=new ArrayList<Trial>();
        for(long seed=202601;seed<=202620;seed++){
            var methods=new ArrayList<>(List.of(Method.values()));
            Collections.rotate(methods,(int)(seed%3));
            for(var method:methods){
                attempts.add(run("soft",soft,stock,seed,method,4000));
                attempts.add(run("hard",hard,stock,seed,method,4000));
                attempts.add(run("shortage",soft,stock.subList(0,18),seed,method,4000));
                attempts.add(run("expired",soft,stock,seed,method,0));
                attempts.add(run("limited",soft,stock,seed,method,15));
            }
        }
        assertEquals(300,attempts.size());
        for(var method:Method.values())
            assertTrue(attempts.stream().anyMatch(t->t.scenario.equals("soft")&&t.method==method&&t.valid()));
        for(var method:List.of(Method.RULE,Method.GENETIC))
            assertTrue(attempts.stream().anyMatch(t->t.scenario.equals("hard")&&t.method==method&&t.valid()));
        assertTrue(attempts.stream().filter(t->t.scenario.equals("expired")).allMatch(Trial::timeout));
        assertTrue(attempts.stream().filter(t->t.scenario.equals("shortage")).noneMatch(Trial::valid));
        var details=new ArrayList<>(List.of("scenario,seed,algorithm,algorithm_version,budget_ms,stop,microseconds,valid,generations,difficulty,coverage,distribution,exposure,overlap,loss,version_ids"));
        attempts.forEach(row->details.add(row.row()));
        Files.write(Path.of("target/r17-trials.csv"),details);
        var summary=new ArrayList<>(List.of("scenario,algorithm,trials,valid,valid_rate,timeout_rate,p50_ms,p95_ms,difficulty,coverage,distribution,exposure,overlap,loss,pairs,improvement"));
        for(String group:List.of("soft","hard","shortage","expired","limited"))
            for(var method:Method.values())summary.add(summarize(attempts,group,method));
        Files.write(Path.of("target/r17-summary.csv"),summary);
    }
}
