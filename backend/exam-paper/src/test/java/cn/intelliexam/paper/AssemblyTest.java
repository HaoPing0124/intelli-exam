package cn.intelliexam.paper;

import org.junit.jupiter.api.Test;
import cn.intelliexam.common.Problem;
import java.util.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static cn.intelliexam.paper.Blueprint.*;

class AssemblyTest {
    static BigDecimal n(int v){return BigDecimal.valueOf(v);}
    static Band band(String type,int count,int score){return new Band(type,count,n(score),null);}
    static Blueprint sample(){
        return new Blueprint(n(100),List.of(band("SINGLE",20,2),band("MULTIPLE",10,3),band("TRUE_FALSE",10,1),
            band("SHORT",2,10)),"COUNT",List.of(30,50,20),List.of(new Quota(1,"SCORE",n(20))),
            List.of(1L),List.of(2L),0,null);
    }
    static Blueprint small(Integer size,List<Quota> quotas){
        return new Blueprint(n(size*2),List.of(band("SINGLE",size,2)),null,null,quotas,null,null,null,null);
    }
    static Item item(long id,String kind,String level,Long...tags){
        return new Item(id,id+1000,kind,level,0,Set.of(tags),false);
    }
    static List<Item> inventory(){
        var items=new ArrayList<Item>();
        for(var b:sample().bands())for(String d:LEVELS)for(int i=0;i<22;i++)
            items.add(item(items.size()+1,b.kind(),d,1L,2L));
        return items;
    }
    static Assembly.Result solve(Blueprint bp,List<Item> items){
        return Assembly.solve(bp,items,2026L,Set.of(),System.nanoTime()+3_000_000_000L);
    }
    @Test void sampleReplay(){
        var data=inventory();
        var r=solve(sample(),data);
        assertArrayEquals(new int[]{13,21,8},sample().targets());
        assertEquals(List.of(13,21,8),r.verification().difficultyCounts());
        assertEquals(10000,r.verification().difficultyCents().stream().mapToInt(i->i).sum());
        assertTrue(r.verification().credits().get(1L)>=2000);
        assertEquals(42,r.seats().size());
        assertTrue(r.seats().stream().anyMatch(s->s.item().questionId()==1));
        assertFalse(r.seats().stream().anyMatch(s->s.item().questionId()==2));
        Collections.reverse(data);
        assertEquals(r.seats(),solve(sample(),data).seats());
    }
    @Test void scoreBased(){
        var bp=new Blueprint(n(10),List.of(band("SINGLE",2,2),band("SHORT",1,6)),"SCORE",
            List.of(20,20,60),null,null,null,null,null);
        assertEquals(List.of(200,200,600),solve(bp,inventory()).verification().difficultyCents());
        assertEquals(List.of(1,1,1),solve(bp,inventory()).verification().difficultyCounts());
    }
    @Test void exactShortage(){
        var bp=new Blueprint(n(10),List.of(new Band("SINGLE",5,n(2),List.of(0,0,5))),null,null,null,null,null,null,null);
        var data=inventory().stream().filter(q->!q.level().equals("HARD")||q.questionId()<=47).toList();
        var p=assertThrows(Problem.class,()->solve(bp,data));
        assertEquals(422,p.status());
        assertTrue(p.getMessage().contains("困难单选要求 5 道，只有 3 道，缺 2 道"),p.getMessage());
    }
    @Test void noDoubleCharge(){
        var bp=small(2,List.of(new Quota(1,"COUNT",n(1)),new Quota(2,"SCORE",n(2))));
        var pool=new ArrayList<>(List.of(item(1,"SINGLE","EASY",1L,2L),item(2,"SINGLE","EASY")));
        var p=assertThrows(Problem.class,()->solve(bp,pool));
        assertEquals(Map.of("reason","CONTRADICTION"),p.details());
        pool.add(item(3,"SINGLE","MEDIUM",1L));
        var result=solve(bp,pool);
        assertEquals(Map.of(1L,1,2L,200),result.verification().credits());
    }
    @Test void contradictionAndTimeoutAreDistinct(){
        var bp=new Blueprint(n(2),small(1,null).bands(),null,null,null,List.of(1L),List.of(1L),0,null);
        assertEquals("PAPER_RULE_UNSATISFIED",assertThrows(Problem.class,()->solve(bp,inventory())).code());
        assertEquals("PAPER_SEARCH_TIMEOUT",assertThrows(Problem.class,()->Assembly.solve(
            sample(),inventory(),1,Set.of(),System.nanoTime()-1)).code());
    }
    @Test void verifyAgainstTampering(){
        var items=inventory();
        var pool=Assembly.index(items);
        var good=new Seat(items.getFirst(),n(2),null);
        assertThrows(Problem.class,()->Examiner.verify(small(2,null),pool,List.of(good,good)));
        assertThrows(Problem.class,()->Examiner.verify(small(1,null),pool,List.of(new Seat(good.item(),n(3),null))));
        assertThrows(Problem.class,()->Examiner.verify(small(1,null),Map.of(),List.of(good)));
        assertThrows(Problem.class,()->Examiner.verify(small(1,null),pool,List.of(new Seat(good.item(),n(2),9L))));
        assertThrows(Problem.class,()->Examiner.verify(small(1,List.of(new Quota(1,"COUNT",n(1)))),pool,List.of(good)));
    }
    @Test void excludeRecentAndMinimizeExposure(){
        var pool=List.of(new Item(1,11,"SINGLE","EASY",0,Set.of(),true),
            new Item(2,12,"SINGLE","EASY",7,Set.of(),false),item(3,"SINGLE","EASY"));
        assertEquals(3L,solve(small(1,null),pool).seats().getFirst().item().questionId());
        assertThrows(Problem.class,()->solve(small(3,null),pool));
        assertEquals(0.5,Examiner.overlap(List.of(1L,2L),List.of(2L,3L,4L)));
        assertEquals(0.0,Examiner.overlap(List.of(),List.of(2L)));
    }
    @Test void avoidPreviousAndNeverDuplicateOriginal(){
        var original=item(1,"SINGLE","EASY");
        var pool=List.of(original,item(2,"SINGLE","EASY"),new Item(1,9999,"SINGLE","EASY",0,Set.of(),false));
        assertEquals(9999L,Assembly.index(pool).get(1L).versionId());
        var b=Assembly.solve(small(1,null),pool,22,Set.of(2L),System.nanoTime()+1_000_000_000L);
        assertEquals(1L,b.seats().getFirst().item().questionId());
        assertThrows(Problem.class,()->solve(small(3,null),pool));
    }
}
