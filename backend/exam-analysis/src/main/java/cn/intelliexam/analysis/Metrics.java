package cn.intelliexam.analysis;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static java.math.BigDecimal.valueOf;

/** 本类只接收已按考生去重的最终分数。计算中不先四舍五入百分比，以免把 59.999% 分进 60% 档。 */
public final class Metrics {
    private static final RoundingMode ROUND=RoundingMode.HALF_UP;
    private static final int[] BOUNDARIES={60,70,80,90};
    public record Student(BigDecimal score, boolean absent, long seconds){}
    public record Summary(int eligible,int participants,int absent,int pending,int passed,int excellent,
                          BigDecimal minimum,BigDecimal maximum,BigDecimal mean,BigDecimal median,
                          BigDecimal standardDeviation,BigDecimal passRate,BigDecimal excellentRate,
                          Long meanSeconds,List<Integer> distribution){}
    public record Rate(String id,String label,BigDecimal earned,BigDecimal possible,BigDecimal rate,int questions){}

    private Metrics(){}

    /** 所有率都以百分数表达，无分母时返回空值，便于前端区分“无人参考”和“所有人零分”。 */
    public static BigDecimal percent(BigDecimal numerator,BigDecimal denominator){
        if(denominator.signum()==0)return null;
        return numerator.movePointRight(2).divide(denominator,2,ROUND);
    }

    public static Summary summary(List<Student> students,BigDecimal full,BigDecimal pass){
        if(full.signum()<=0||pass.signum()<0||pass.compareTo(full)>0)throw new IllegalArgumentException("考试分值范围无效");
        int absent=0,passed=0;
        int[] bands=new int[BOUNDARIES.length+1];
        long seconds=0;
        BigDecimal total=BigDecimal.ZERO,squares=BigDecimal.ZERO;
        List<BigDecimal> scores=new ArrayList<>();
        for(var person:students){
            if(person.absent()){absent++;continue;}
            BigDecimal score=person.score();
            if(score==null)continue;
            if(score.signum()<0||score.compareTo(full)>0)throw new IllegalArgumentException("成绩超出考试分值");
            scores.add(score);
            seconds+=person.seconds();
            total=total.add(score);
            squares=squares.add(score.multiply(score));
            if(score.compareTo(pass)>=0)passed++;
            int k=0;
            for(int boundary:BOUNDARIES){
                if(score.movePointRight(2).compareTo(full.multiply(valueOf(boundary)))<0)break;
                k++;
            }
            bands[k]++;
        }
        int n=scores.size(),excellent=bands[4],pending=students.size()-n-absent;
        var distribution=Arrays.stream(bands).boxed().toList();
        if(n==0)return new Summary(students.size(),0,absent,pending,0,0,null,null,null,null,null,null,null,null,distribution);
        scores.sort(BigDecimal::compareTo);
        var size=valueOf(n);
        var median=scores.get((n-1)/2).add(scores.get(n/2)).divide(valueOf(2),2,ROUND);
        // 班级是全体而非抽样，总体标准差的分母为 n。先按精确十进制做差，再开方。
        var deviation=squares.multiply(size).subtract(total.multiply(total)).sqrt(MathContext.DECIMAL128).divide(size,2,ROUND);
        return new Summary(students.size(),n,absent,pending,passed,excellent,scores.getFirst(),scores.getLast(),
            total.divide(size,2,ROUND),median,deviation,percent(valueOf(passed),size),percent(valueOf(excellent),size),
            valueOf(seconds).divide(size,0,ROUND).longValueExact(),distribution);
    }

    /** 高低组各取 27% 向下取整，至少一人。同分按资格编号排序。全员同分时不作区分度判断。 */
    public static int groupSize(Summary s){
        return s.participants()<2||s.maximum().compareTo(s.minimum())==0?0:Math.max(1,s.participants()*27/100);
    }
    public static BigDecimal discrimination(BigDecimal high,BigDecimal low,int groupSize,BigDecimal points){
        return groupSize==0?null:high.subtract(low).divide(valueOf(groupSize).multiply(points),4,ROUND);
    }

    /** 对题型和每个标签分别累计分子分母。标签间有重叠，禁止用这些结果反推总分。 */
    public static final class Bucket {
        private BigDecimal earned=BigDecimal.ZERO, possible=BigDecimal.ZERO;
        private int questions;
        public void add(BigDecimal scoreSum,BigDecimal maxPerPerson,int participants){
            earned=earned.add(scoreSum);
            possible=possible.add(maxPerPerson.multiply(valueOf(participants)));
            questions++;
        }
        public Rate rate(String id,String label){
            return new Rate(id,label,earned,possible,percent(earned,possible),questions);
        }
    }
}
