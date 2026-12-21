package cn.intelliexam.question;

import cn.intelliexam.common.Problem;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static cn.intelliexam.question.QuestionInput.*;
import static org.junit.jupiter.api.Assertions.*;

class QuestionRulesTest {
    QuestionInput sample(String type,List<Choice> options,List<String> keys,List<Criterion> rubric){
        return new QuestionInput(1,null,type,"<p>题干</p><script>alert(1)</script>","EASY",BigDecimal.TEN,
            options,keys,"参照答案","<b onclick='evil()'>解释</b>",false,rubric,"",null,null,null);
    }
    List<Choice> options=List.of(new Choice("A","红"),new Choice("B","蓝"));

    @Test void sanitizeHtmlAndKeepFormatting(){
        var q=QuestionRules.validate(sample("SINGLE",options,List.of("A"),null));
        assertEquals("<p>题干</p>",q.stem());assertEquals("<b>解释</b>",q.explanation());
    }
    @Test void rejectUnknownAnswer(){assertThrows(Problem.class,()->QuestionRules.validate(sample("SINGLE",options,List.of("C"),null)));}
    @Test void multiNeedsTwo(){assertThrows(Problem.class,()->QuestionRules.validate(sample("MULTIPLE",options,List.of("A"),null)));}
    @Test void rejectDuplicateKeys(){assertThrows(Problem.class,()->QuestionRules.validate(sample("MULTIPLE",options,List.of("A","A"),null)));}
    @Test void trueFalseIds(){assertThrows(Problem.class,()->QuestionRules.validate(sample("TRUE_FALSE",options,List.of("A"),null)));}
    @Test void rubricSum(){
        assertThrows(Problem.class,()->QuestionRules.validate(sample("SHORT",null,null,
            List.of(new Criterion("k","要点",BigDecimal.ONE,null,null,null)))));
        assertEquals(1,QuestionRules.validate(sample("SHORT",null,null,
            List.of(new Criterion("k","要点",BigDecimal.TEN,null,null,null)))).rubric().size());
    }
    @Test void canonicalText(){assertEquals(QuestionRules.fingerprint("Ｃ 语言"),QuestionRules.fingerprint("<b>c语言</b>"));}
}
