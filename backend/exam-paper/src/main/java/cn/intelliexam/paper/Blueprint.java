package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import java.math.BigDecimal;
import java.util.*;
import static cn.intelliexam.common.Problem.require;

/** 比例是 0..100 的整数百分数。金额统一转换成 0.01 分为单位的整数再参与求解。 */
public record Blueprint(BigDecimal total, List<Band> bands, String basis, List<Integer> ratios,
                        List<Quota> quotas, List<Long> include, List<Long> exclude,
                        Integer recentDays, List<Long> bankIds) {
    public static final List<String> LEVELS=List.of("EASY","MEDIUM","HARD");
    public static final List<String> LABELS=List.of("简单","中等","困难");
    public static final Map<String,String> NAMES=Map.of("SINGLE","单选","MULTIPLE","多选",
        "TRUE_FALSE","判断","SHORT","简答","FILL","填空");
    public record Band(String kind,int count,BigDecimal points,List<Integer> minimum) {
        public Band { minimum=minimum==null||minimum.isEmpty()?List.of(0,0,0):minimum; }
        int value(){return cents(points);}
    }
    public record Quota(long pointId,String basis,BigDecimal minimum) {
        int units(){return "COUNT".equals(basis)?minimum.intValueExact():cents(minimum);}
        int cost(Band band){return "COUNT".equals(basis)?1:band.value();}
    }
    public record Item(long questionId,long versionId,String kind,String level,int exposure,
                       Set<Long> tags,boolean recent){}
    public record Seat(Item item,BigDecimal points,Long credit){}
    public Blueprint {
        basis=basis==null?"COUNT":basis;
        ratios=ratios==null?List.of():ratios;
        quotas=quotas==null?List.of():quotas;
        include=include==null?List.of():include;
        exclude=exclude==null?List.of():exclude;
        bankIds=bankIds==null?List.of():bankIds;
        recentDays=recentDays==null?0:recentDays;
    }
    public static int cents(BigDecimal value) {
        require(value!=null&&value.signum()>0&&value.scale()<=2&&value.compareTo(BigDecimal.valueOf(1000000))<=0,
            "分值需为正数，最多两位小数，总分不超过 100 万");
        return value.movePointRight(2).intValueExact();
    }
    public static Problem failure(String reason,String message) {
        return new Problem(422,"PAPER_RULE_UNSATISFIED",message,Map.of("reason",reason));
    }
    static void consistent(boolean condition,String msg){
        if(!condition)throw failure("CONTRADICTION",msg);
    }
    private static boolean validBasis(String s){return "COUNT".equals(s)||"SCORE".equals(s);}
    private static void numbers(List<Integer> values){
        require(values.size()==3&&values.stream().allMatch(x->x!=null&&x>=0&&x<=500),"简单、中等、困难需要三项非负整数");
    }
    private static void ids(List<Long> values,int max){
        require(values.size()<=max&&values.stream().allMatch(x->x!=null&&x>0)
            &&new HashSet<>(values).size()==values.size(),"编号无效、过多或重复");
    }
    public Map<String,Band> validate(){
        require(bands!=null&&!bands.isEmpty()&&bands.size()<=NAMES.size(),"请设置题型与分值");
        require(recentDays>=0&&recentDays<=3650&&validBasis(basis),"排除天数或难度口径无效");
        ids(include,500);ids(exclude,5000);ids(bankIds,500);
        consistent(Collections.disjoint(include,exclude),"必选题与排除题冲突");
        var map=new LinkedHashMap<String,Band>();
        long sum=0;
        for(var b:bands){
            require(b!=null&&b.kind()!=null&&NAMES.containsKey(b.kind())&&map.put(b.kind(),b)==null,"题型无效或重复");
            require(b.count()>0&&b.count()<=500&&b.value()<=1000000,"每种题数量为 1 到 500，单题最多 1 万分");
            numbers(b.minimum());
            consistent(b.minimum().stream().mapToInt(i->i).sum()<=b.count(),NAMES.get(b.kind())+"的难度下限超过题量");
            sum+=(long)b.count()*b.value();
        }
        consistent(sum==cents(total),"题量与单题分值合计不等于卷面总分");
        require(length()<=500,"单卷至多 500 题");
        if(!ratios.isEmpty()){
            numbers(ratios);
            consistent(ratios.stream().mapToInt(i->i).sum()==100,"难度比例之和必须为 100%");
        }
        Set<Long> tags=new HashSet<>();
        require(quotas.size()<=50,"最多 50 条知识点配额");
        for(var q:quotas){
            require(q!=null&&q.pointId()>0&&tags.add(q.pointId())&&validBasis(q.basis()),"知识点重复或口径无效");
            cents(q.minimum());
            require(!q.basis().equals("COUNT")||q.minimum().stripTrailingZeros().scale()<=0,"知识点题数必须为整数");
            consistent(q.units()<=(q.basis().equals("COUNT")?length():sum),"知识点最低需求超过试卷容量");
        }
        return map;
    }
    public int length(){return bands.stream().mapToInt(Band::count).sum();}
    int cost(Band b){return basis.equals("COUNT")?1:b.value();}

    /** 最大余数法。同余数按从易到难分配，确保给定输入得到唯一取整结果。 */
    public int[] targets(){
        if(ratios.isEmpty())return new int[0];
        int units=basis.equals("COUNT")?length():cents(total);
        int[] result=new int[3],rem=new int[3];
        int left=units;
        for(int i=0;i<3;i++){
            long raw=(long)ratios.get(i)*units;
            result[i]=(int)(raw/100); rem[i]=(int)(raw%100); left-=result[i];
        }
        while(left-->0){
            int pick=0;
            for(int j=1;j<3;j++)if(rem[j]>rem[pick])pick=j;
            result[pick]++;rem[pick]=-1;
        }
        return result;
    }
}
