package cn.intelliexam.grading;

import cn.intelliexam.common.Problem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** 客观题评分只使用已冻结的满分、稳定选项 ID 和本次考试的有效答案。 */
public final class Marking {
    private static final BigDecimal ZERO=BigDecimal.ZERO.setScale(2);
    private Marking(){}

    public static BigDecimal score(String kind,BigDecimal points,List<String> correct,boolean partial,
                                   List<String> selected,String text){
        if("SHORT".equals(kind))throw Problem.bad("简答题必须经教师签认");
        if(correct.isEmpty())throw Problem.conflict("题目缺少有效评分依据");
        BigDecimal full=points.setScale(2,RoundingMode.UNNECESSARY);
        if("FILL".equals(kind)){
            if(text==null||text.isBlank())return ZERO;
            // 每行对应一空。保留空行以免错位，区分大小写。
            var answers=Arrays.stream(text.split("\\R",-1)).map(String::strip).toList();
            return correct.stream().map(String::strip).toList().equals(answers)?full:ZERO;
        }
        if(!Set.of("SINGLE","MULTIPLE","TRUE_FALSE").contains(kind))throw Problem.bad("未知题型");
        if(selected==null||selected.isEmpty())return ZERO;
        Set<String> expected=new HashSet<>(correct);
        Set<String> actual=new HashSet<>(selected);
        if(!expected.containsAll(actual))return ZERO;
        if(actual.equals(expected))return full;
        if(!"MULTIPLE".equals(kind)||!partial)return ZERO;
        return full.multiply(BigDecimal.valueOf(actual.size()))
            .divide(BigDecimal.valueOf(expected.size()),2,RoundingMode.HALF_UP);
    }

    public static void manual(BigDecimal points,BigDecimal full){
        Problem.require(points!=null&&points.scale()<=2&&points.signum()>=0&&points.compareTo(full)<=0,
            "评分须在 0 与题目满分之间，最多保留两位小数");
    }
}
