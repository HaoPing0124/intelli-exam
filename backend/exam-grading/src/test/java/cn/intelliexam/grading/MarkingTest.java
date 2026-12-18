package cn.intelliexam.grading;

import cn.intelliexam.common.Problem;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MarkingTest {
    private static final BigDecimal FOUR=new BigDecimal("4");
    private static BigDecimal multi(String keys,String marked,boolean partial){
        List<String> selected=marked==null?null:marked.isEmpty()?List.of():List.of(marked.split(""));
        return Marking.score("MULTIPLE",FOUR,List.of(keys.split("")),partial,selected,null);
    }
    @Test void objective(){
        for(var kind:List.of("SINGLE","TRUE_FALSE")){
            assertEquals(new BigDecimal("4.00"),Marking.score(kind,FOUR,List.of("T"),false,List.of("T"),null));
            assertEquals(new BigDecimal("0.00"),Marking.score(kind,FOUR,List.of("T"),false,List.of("F"),null));
        }
    }
    @Test void setsAndPartial(){
        assertEquals("4.00",multi("ABCD","DBAC",false).toPlainString());
        assertEquals("3.00",multi("ABCD","ABC",true).toPlainString());
        assertEquals("0.00",multi("ABCD","ABC",false).toPlainString());
        assertEquals("0.00",multi("ABCD","ABE",true).toPlainString());
        assertEquals("0.00",multi("ABCD",null,true).toPlainString());
        assertEquals("0.00",multi("ABCD","",true).toPlainString());
        assertEquals("1.00",multi("ABCD","AAA",true).toPlainString());
    }
    @Test void roundEachItemBeforeSumming(){
        var one=multi("ABC","A",true);
        assertEquals("1.33",one.toPlainString());
        assertEquals("3.99",one.add(one).add(one).toPlainString());
        assertEquals("2.67",multi("ABC","AB",true).toPlainString());
        assertEquals("0.13",Marking.score("MULTIPLE",new BigDecimal("0.25"),
            List.of("A","B"),true,List.of("B"),null).toPlainString());
    }
    @Test void fillInOrder(){
        for(var text:new String[]{" ab \r\n cd","ab\ncd"}){
            assertEquals("4.00",Marking.score("FILL",FOUR,List.of(" ab","cd"),false,List.of(),text).toPlainString());
        }
        for(var text:new String[]{null,"","ab\nCD","cd\nab","ab\n\ncd"}){
            assertEquals("0.00",Marking.score("FILL",FOUR,List.of("ab","cd"),false,List.of(),text).toPlainString());
        }
    }
    @Test void malformed(){
        for(String kind:List.of("SHORT","OTHER"))assertThrows(Problem.class,()->
            Marking.score(kind,FOUR,List.of("A"),false,List.of(),null));
        assertThrows(Problem.class,()->Marking.score("SINGLE",FOUR,List.of(),false,List.of(),null));
        assertEquals("0.00",Marking.score("SINGLE",FOUR,List.of("A","B"),true,List.of("A"),null).toPlainString());
    }
    @Test void bounds(){
        for(var bad:new BigDecimal[]{null,new BigDecimal("-0.01"),new BigDecimal("0.123"),new BigDecimal("4.01")})
            assertThrows(Problem.class,()->Marking.manual(bad,FOUR));
        assertDoesNotThrow(()->Marking.manual(FOUR,FOUR));
        assertDoesNotThrow(()->Marking.manual(BigDecimal.ZERO,FOUR));
    }
}
