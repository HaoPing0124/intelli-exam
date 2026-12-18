package cn.intelliexam.examination;

import cn.intelliexam.common.Problem;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;

class AnswerBookTest {
    private final List<String> order=List.of("B","D","A","C");
    @Test void resolveOrder(){
        assertEquals(List.of("D","A"),AnswerBook.resolve("MULTIPLE",order,List.of("opt_3","opt_2"),""));
        assertEquals(List.of("B"),AnswerBook.resolve("SINGLE",order,List.of("opt_1"),""));
        assertEquals(List.of(),AnswerBook.resolve("FILL",List.of(),null,"示例"));
        assertEquals(List.of(),AnswerBook.resolve("TRUE_FALSE",order,null,""));
    }
    @Test void rejectInvalid(){
        assertThrows(Problem.class,()->AnswerBook.resolve("SHORT",order,List.of("opt_2"),""));
        assertThrows(Problem.class,()->AnswerBook.resolve("SINGLE",order,List.of("opt_2","opt_3"),""));
        assertThrows(Problem.class,()->AnswerBook.resolve("MULTIPLE",order,List.of("opt_2","opt_2"),""));
        assertThrows(Problem.class,()->AnswerBook.resolve("MULTIPLE",order,List.of("A"),""));
        assertThrows(Problem.class,()->AnswerBook.resolve("TRUE_FALSE",order,null,"A"));
        assertThrows(Problem.class,()->AnswerBook.resolve("SHORT",order,null,"x".repeat(20001)));
        assertThrows(Problem.class,()->AnswerBook.key("../x"));
        assertThrows(Problem.class,()->AnswerBook.key(null));
        assertDoesNotThrow(()->AnswerBook.key("save-701-902-3"));
    }
}
