package cn.intelliexam.question;

import java.math.BigDecimal;
import java.util.List;

/** 使用稳定选项 ID，答题时按个人顺序映射 A/B/C。评分表与题目版本一起冻结。 */
public record QuestionInput(long bankId,String externalNo,String kind,String stem,
        String difficulty,BigDecimal points,List<Choice> options,List<String> correct,
        String referenceText,String explanation,Boolean partialCredit,List<Criterion> rubric,
        String source,List<Long> pointIds,List<Long> fileIds,Integer expectedVersion){
    public record Choice(String id,String content){}
    public record Criterion(String id,String label,BigDecimal points,String equivalents,
                            String deduction,BigDecimal maxDeduction){}
}
