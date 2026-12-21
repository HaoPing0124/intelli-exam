package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static cn.intelliexam.paper.Blueprint.*;
import static cn.intelliexam.paper.AssemblyTest.*;
import static org.junit.jupiter.api.Assertions.*;

class BlueprintTest {
    private static Blueprint rules(List<Band> bands,String basis,List<Integer> ratios,List<Quota> quotas,List<Long> include,int recent){
        return new Blueprint(n(2),bands,basis,ratios,quotas,include,null,recent,List.of(5L));
    }
    private final Band single=band("SINGLE",1,2);
    private final List<Band> bands=List.of(single);
    private final Quota quota=new Quota(7,"COUNT",n(1));
    private static void invalid(Blueprint bp){assertThrows(Problem.class,bp::validate);}
    @Test void invalidBand(){
        for(var b:Arrays.asList(null,band(null,1,2),band("BAD",1,2),band("SINGLE",0,2),
            band("SINGLE",501,1),band("SINGLE",1,10001),band("SINGLE",1,1),
            new Band("SINGLE",1,n(2),List.of(1,1,0)),
            new Band("SINGLE",1,n(2),List.of(-1,0,0)))){
            invalid(rules(Collections.singletonList(b),null,null,null,null,0));
        }
        invalid(rules(null,null,null,null,null,0));
        invalid(rules(List.of(),null,null,null,null,0));
        invalid(rules(Collections.nCopies(6,single),null,null,null,null,0));
        invalid(rules(List.of(single,single),null,null,null,null,0));
        invalid(new Blueprint(n(502),List.of(band("SINGLE",500,1),band("SHORT",1,2)),null,null,null,null,null,null,null));
        assertDoesNotThrow(()->rules(List.of(new Band("SINGLE",1,n(2),List.of())),null,null,null,null,0).validate());
    }
    @Test void invalidRatiosAndIds(){
        for(var ratios:List.of(List.of(5),List.of(1,1,1),List.of(0,501,0),Arrays.asList(30,null,20)))
            invalid(rules(bands,"COUNT",ratios,null,null,1));
        for(var ids:List.of(List.of(0L),List.of(1L,1L),Arrays.asList(null,1L),Collections.nCopies(501,1L)))
            invalid(rules(bands,null,null,null,ids,0));
        invalid(rules(bands,"BY_TIME",null,null,null,1));
        invalid(rules(bands,null,null,null,null,-1));
        invalid(rules(bands,null,null,null,null,3651));
        for(var value:Arrays.asList(null,n(-2),n(1000001),new BigDecimal("0.001")))
            assertThrows(Problem.class,()->cents(value));
    }
    @Test void invalidQuota(){
        for(var q:Arrays.asList(null,new Quota(0,"COUNT",n(1)),new Quota(1,"xxx",n(1)),
            new Quota(1,"COUNT",new BigDecimal("0.1")),new Quota(1,"COUNT",n(2)),new Quota(1,"SCORE",n(3))))
            invalid(rules(bands,null,null,Collections.singletonList(q),null,0));
        invalid(rules(bands,null,null,List.of(quota,quota),null,0));
        invalid(rules(bands,null,null,Collections.nCopies(51,quota),null,0));
    }
    @Test void contradictionsDetectedBeforeSearch(){
        var items=List.of(item(1,"SINGLE","EASY"),item(2,"SINGLE","EASY"));
        for(var bp:List.of(rules(bands,null,null,List.of(quota),null,0),
            rules(bands,null,null,List.of(new Quota(7,"SCORE",n(2))),null,0),
            rules(bands,null,null,null,List.of(1L,2L),0),rules(bands,null,null,null,List.of(99L),0),
            rules(bands,"SCORE",List.of(0,0,100),null,null,0))){
            assertThrows(Problem.class,()->solve(bp,items));
        }
        var fixed=rules(List.of(new Band("SINGLE",1,n(2),List.of(1,0,0))),null,List.of(100,0,0),null,null,0);
        assertEquals(1,solve(fixed,items).verification().count());
    }
    @Test void forgedQuestions(){
        var items=List.of(item(1,"SINGLE","EASY",1L),item(2,"SINGLE","HARD"),
            new Item(3,3,"SINGLE","EASY",0,Set.of(),true),item(4,"SINGLE","unknown"),item(5,"SHORT","EASY"));
        var map=Assembly.index(items);
        for(int i=2;i<5;i++){
            var s=new Seat(items.get(i),n(2),null);
            assertThrows(Problem.class,()->Examiner.verify(small(1,null),map,List.of(s)));
        }
        var easy=List.of(new Seat(items.getFirst(),n(2),null));
        var minHard=List.of(new Band("SINGLE",1,n(2),List.of(0,0,1)));
        for(var bp:List.of(rules(bands,null,null,null,List.of(2L),0),rules(minHard,null,null,null,null,0),
            rules(bands,null,List.of(0,0,100),null,null,0),
            new Blueprint(n(2),bands,null,null,null,null,List.of(1L),0,null),small(2,null))){
            assertThrows(Problem.class,()->Examiner.verify(bp,map,easy));
        }
        assertThrows(Problem.class,()->Examiner.verify(small(1,List.of(quota)),map,List.of(new Seat(items.getFirst(),n(2),7L))));
    }
}
