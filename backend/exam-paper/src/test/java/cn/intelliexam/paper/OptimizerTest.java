package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.intelliexam.paper.AssemblyTest.*;
import static cn.intelliexam.paper.Blueprint.*;
import static cn.intelliexam.paper.Quality.*;

class OptimizerTest {
    static Optimization genetic(){
        return new Optimization(Method.GENETIC,List.of(30,50,20),
            List.of(new Target(1,1),new Target(2,1)),null,true,16,15,4);
    }
    private static PaperWriter.Solution solve(Blueprint bp,Optimization opt,List<Item> data,Set<Long> previous){
        return Optimizer.solve(bp,opt,data,2026,previous,System.nanoTime()+5_000_000_000L);
    }
    private static Breakdown quality(PaperWriter.Solution result){return (Breakdown)result.diagnostics().get("quality");}

    @Test void lossesAreNormalizedAndMultiTagScoresAreShared(){
        var bp=small(2,null);
        var pool=List.of(item(1,"SINGLE","EASY",1L,2L),
            new Item(2,102,"SINGLE","MEDIUM",4,Set.of(),false),
            new Item(3,103,"SINGLE","MEDIUM",4,Set.of(),false));
        var seats=List.of(new Seat(pool.getFirst(),n(2),null),new Seat(pool.get(1),n(2),null));
        var result=new Quality(bp,genetic(),pool,Set.of(1L)).evaluate(seats,Examiner.verify(bp,Assembly.index(pool),seats));
        var metrics=result.metrics();
        assertEquals(List.of(0.25,0.25,0.5),metrics.get(2).actual());
        assertArrayEquals(new double[]{0.2,0,0.5,0.375,1},metrics.stream().mapToDouble(Metric::loss).toArray(),1e-9);
        assertArrayEquals(new double[]{0.45,0.25,0.15,0.1,0.05},metrics.stream().mapToDouble(Metric::weight).toArray(),1e-9);
        assertEquals(0.2525,result.loss(),1e-9);
    }

    @Test void hardLocksAndNoHistoryDoNotDiluteWeights(){
        var opt=new Optimization(Method.GENETIC,null,genetic().targets(),null,false,6,5,1);
        var data=inventory();
        var result=solve(sample(),opt,data,Set.of());
        var metrics=quality(result).metrics();
        assertEquals(0,metrics.get(0).weight());
        assertEquals(0,metrics.get(3).weight());
        assertEquals(0,metrics.get(4).weight());
        assertEquals(0,metrics.get(1).weight());
        assertEquals(1,metrics.get(2).weight());
        assertEquals("STAGNATION",result.diagnostics().get("stop"));
        assertEquals("FIXED",solve(small(1,null),genetic(),List.of(data.getFirst()),Set.of()).diagnostics().get("stop"));
        var noTarget=new Optimization(Method.GENETIC,null,null,null,false,null,null,null);
        assertEquals("FIXED",solve(sample(),noTarget,data,Set.of()).diagnostics().get("stop"));
    }

    @Test void mandatoryAndQuotaTogetherCanFixCoverageAndOverlap(){
        var bp=new Blueprint(n(4),small(2,null).bands(),null,null,
            List.of(new Quota(2,"COUNT",n(1))),List.of(1L),null,null,null);
        var data=List.of(item(1,"SINGLE","EASY",1L),item(2,"SINGLE","HARD",2L),
            item(3,"SINGLE","MEDIUM",2L));
        for(var previous:List.of(Set.of(1L,4L),Set.of(2L,3L))){
            var metrics=quality(solve(bp,genetic(),data,previous)).metrics();
            assertEquals(0.5,metrics.get(4).loss());
            assertArrayEquals(new double[]{0.75,0,0.25,0,0},
                metrics.stream().mapToDouble(Metric::weight).toArray(),1e-9);
        }
    }

    @Test void oneGenerationAndFullQuotaCoverage(){
        var data=List.of(item(1,"SINGLE","MEDIUM",1L),item(2,"SINGLE","HARD",1L),
            item(3,"SINGLE","MEDIUM",1L),item(4,"SINGLE","EASY",1L));
        var bp=small(1,List.of(new Quota(1,"COUNT",n(1))));
        var opt=new Optimization(Method.GENETIC,List.of(0,100,0),List.of(new Target(1,1)),null,false,8,1,2);
        var result=solve(bp,opt,data,Set.of());
        assertEquals(1,result.diagnostics().get("generations"));
        assertEquals("GENERATIONS",result.diagnostics().get("stop"));
        assertEquals(0,quality(result).metrics().get(1).weight());
    }

    @Test void legalEliteAndFrozenSlotsReplayAcrossInputOrder(){
        var data=new ArrayList<Item>();
        for(int i=1;i<=40;i++)data.add(new Item(i,100+i,"SINGLE",LEVELS.get(i%3),i%5,
            i%4==0?Set.of(1L,2L):i%2==0?Set.of(2L):Set.of(),i==6));
        var bp=new Blueprint(n(16),List.of(new Band("SINGLE",8,n(2),List.of(1,0,1))),null,null,
            List.of(new Quota(1,"COUNT",n(2)),new Quota(2,"SCORE",n(4))),List.of(3L),List.of(2L),0,null);
        var previous=Set.of(1L,3L,5L);
        var opt=genetic();
        var base=solve(bp,new Optimization(Method.RULE,opt.difficulty(),opt.targets(),null,true,null,null,null),data,previous);
        var best=solve(bp,opt,data,previous);
        assertTrue(quality(best).loss()<=quality(base).loss());
        assertTrue((int)best.diagnostics().get("repairs")>0);
        assertTrue(best.verification().valid());
        assertEquals(8,best.seats().stream().map(Seat::item).distinct().count());
        assertEquals(base.seats().stream().map(s->s.item().questionId()).toList().indexOf(3L),
            best.seats().stream().map(s->s.item().questionId()).toList().indexOf(3L));
        Collections.reverse(data);
        var replay=solve(bp,opt,data,previous);
        assertEquals(best.seats(),replay.seats());
        assertEquals(quality(best),quality(replay));
        assertEquals(best.diagnostics().get("generations"),replay.diagnostics().get("generations"));
    }

    @Test void scoreBasisAndCoverage(){
        var bands=List.of(band("SINGLE",1,2),band("SHORT",1,8));
        var bp=new Blueprint(n(10),bands,"SCORE",null,null,null,null,null,null);
        var data=List.of(item(1,"SINGLE","HARD",1L),item(2,"SHORT","EASY"),item(3,"SHORT","EASY"));
        var metrics=quality(solve(bp,genetic(),data,Set.of())).metrics();
        assertEquals(List.of(0.8,0.0,0.2),metrics.getFirst().actual());
        assertEquals(0.5,metrics.get(1).loss());
        assertEquals(List.of(0.2,0.0,0.8),metrics.get(2).actual());
    }

    @Test void randomFailureIsNeverSavedAndTimeoutIsNotUnsatisfiable(){
        var data=List.of(item(1,"SINGLE","HARD"));
        var opt=new Optimization(Method.RANDOM,null,null,null,false,null,null,null);
        assertTrue(solve(small(1,null),opt,data,Set.of()).verification().valid());
        assertEquals("PAPER_VERIFICATION_FAILED",assertThrows(Problem.class,
            ()->solve(small(2,null),opt,data,Set.of())).code());
        for(var method:Method.values()){
            var choice=new Optimization(method,null,null,null,false,null,null,null);
            assertEquals("PAPER_SEARCH_TIMEOUT",assertThrows(Problem.class,
                ()->Optimizer.solve(small(1,null),choice,data,1,Set.of(),0)).code());
        }
    }

    @Test void noDiversityReturnsTheLegalBaseline(){
        var data=List.of(item(1,"SINGLE","EASY",1L),item(2,"SINGLE","HARD"));
        var bp=small(1,List.of(new Quota(1,"COUNT",n(1))));
        var solved=solve(bp,genetic(),data,Set.of());
        assertEquals("NO_DIVERSITY",solved.diagnostics().get("stop"));
        assertEquals(1,solved.seats().getFirst().item().questionId());
    }

    @Test void rejectInvalidOptionsAndInactiveWeights(){
        var data=inventory();
        var bp=small(1,null);
        var opt=genetic();
        assertThrows(Problem.class,()->solve(sample(),opt,data,Set.of()));
        for(var bad:List.of(
            new Optimization(null,null,null,null,false,101,1,1),
            new Optimization(null,null,null,null,false,1,1,1),
            new Optimization(null,null,null,null,false,2,0,1),
            new Optimization(null,null,null,null,false,2,201,1),
            new Optimization(null,null,null,null,false,2,1,0),
            new Optimization(null,null,null,null,false,2,1,201),
            new Optimization(null,null,null,List.of(1,2,3,4),false,null,null,null),
            new Optimization(null,null,null,Arrays.asList(1,2,3,null,5),false,null,null,null),
            new Optimization(null,null,null,List.of(1,2,3,4,10001),false,null,null,null),
            new Optimization(null,null,null,List.of(1,2,3,4,-1),false,null,null,null),
            new Optimization(null,List.of(100),null,null,false,null,null,null),
            new Optimization(null,List.of(101,0,0),null,null,false,null,null,null),
            new Optimization(null,List.of(20,90,-10),null,null,false,null,null,null),
            new Optimization(null,Arrays.asList(20,80,null),null,null,false,null,null,null),
            new Optimization(null,List.of(1,2,3),null,null,false,null,null,null),
            new Optimization(null,null,Collections.singletonList(null),null,false,null,null,null),
            new Optimization(null,null,Collections.nCopies(51,new Target(1,1)),null,false,null,null,null),
            new Optimization(null,null,List.of(new Target(0,1)),null,false,null,null,null),
            new Optimization(null,null,List.of(new Target(1,0)),null,false,null,null,null),
            new Optimization(null,null,List.of(new Target(1,10001)),null,false,null,null,null),
            new Optimization(null,null,List.of(new Target(1,1),new Target(1,2)),null,false,null,null,null),
            new Optimization(null,opt.difficulty(),null,List.of(0,1,1,1,1),false,null,null,null)
        ))assertThrows(Problem.class,()->solve(bp,bad,data,Set.of()));
    }
}
