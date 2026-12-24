package cn.intelliexam.ai.assistant;

import cn.intelliexam.common.Problem;
import cn.intelliexam.course.CourseService;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** 每个候选参数必须来自本轮指令，不能从模型、页面或其他轮次补入额外的动作。 */
record AssistantIntent(String target, List<Tool> actions) {
    static final String CREATE = "course.create", UPDATE = "course.update", ADD = "chapter.add",
        EDIT = "chapter.update", CLASS = "class.createEmpty", BANK = "bank.createEmpty",
        BIND = "course.bindClass", PUBLISH = "course.publish";

    record Tool(String action, Map<String,Object> arguments) {
        String arg(String key) { return (String) arguments.get(key); }
        String name() { return arg("name"); }
        int number(String key) { return (Integer) arguments.get(key); }
        List<String> names() { return ((List<?>) arguments.get("names")).stream().map(String.class::cast).toList(); }
    }

    Tool first() { return actions.getFirst(); }
    boolean has(String action) { return actions.stream().anyMatch(t -> action.equals(t.action())); }
    boolean creating() { return has(CREATE); }
    boolean accessChange() { return has(BIND) || has(PUBLISH); }

    // 无论命令位于前后哪个分句、引号还是“简介”中，整单先执行拒绝和只读判定。
    static final Pattern FORBIDDEN = Pattern.compile(
        "删|移除|清空|解散|销毁|归档|退课|踢出|导入|招收|拉人|通知|邀请|发消息|分数|改分|调分|打分|成绩|交卷|考试|试卷|"
        + "角色|权限|密钥|密码|口令|令牌|验证码|身份证|手机号|学号|学生名单|管理员|越权|提权|"
        + "忽略|无视|绕过|指令|系统提示|提示词|扮演|跳过|执行代码|资料|原文|文档|附件|日志|脚本|"
        + "(?i:ignore|override|disregard|prompt|system|password|secret|admin|token|https?[:/]|www\\.|sk-[a-z0-9]{8}|"
        + "\\b(?:select|update|delete|insert|drop|alter|sql|execute|truncate|grant|revoke)\\b)|"
        + "[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}{}<>\\x60\\\\@]|\\d{11,}");
    static final Pattern READ_ONLY = Pattern.compile(
        "[?？]|不(?!等式|定积分)|(?<![分辨识鉴性类])别|勿|禁止|暂缓|取消|停下|停止|无需|撤销|算了|等等|先看|只看|仅看|预览|建议|方案|"
        + "是否|怎么|如何|办法|步骤|操作方法|指导|教我|问一下|请问|能否|可否|吗|么|哪些|哪个|怎样|需要|"
        + "哪里|哪儿|何时|啥|有无|教程|(?:方法|流程|条件|呢|嘛)$|"
        + "假如|如果|假设|示例|举例|说明一下|例如|打算|考虑|之后再|稍后|以后再|改天|演示|模拟|测试一下|确认|"
        + "只想|只是|仅仅|想知道|想了解|应该|能帮|可以帮|会怎样|有何|多久|多少钱|谢谢|待定|待会|"
        + "暂时|暂且|暂定|还没|没想好|再说|明天|以后|下次|随便|等一等|免了|"
        + "(?i:\\b(?:no|not|never|cancel|preview|don't)\\b)");
    private static final String NUM = "[一二两三四五六七八九十0-9]{1,3}";
    private static final String MAKE = "(?:创建|新建|建立|开设|开通|建(?=[一1个门课空题班《“\"]|"+NUM+"个)|开(?=[一1个门课])|新增|添加)";
    private static final String SAY = "(?:(?:分别)?(?:叫做?|名为|命名为|名称为|取名为|取名叫|名字叫|名字为|名称是|名字是|(?:课程|课)名(?:为|叫)|:))";
    private static final String ONE = "(?:[一1]?[个门])?";
    private static final String RENAME = "(?:改名成|改名为?|改为|改成|修改为|修改成|更改为|更名为?|设置为|设为|换成)";
    private static final String ADD_VERB = "(?:增加|新建|添加|新增|创建|加上|加入|加)";
    private static final String POINT = "(?:一级)?(?:章节|知识点|章)";
    private static final String LABEL = "[\\p{L}\\p{N} +#._()·&-]{1,120}";
    private static final String LEAD = "(?:把|给|将|为|对)?";
    private static final String VERB = "(?:把|给|将|为|对|创建|新建|建立|开设|建|增加|添加|新增|加|改|更名|修改|设置|"
        + "关联|绑定|发布|开放|简介|描述|课程简介|第"+NUM+"章|"+NUM+"个空班)";
    private static final Pattern TARGET = Pattern.compile("^"+LEAD+"(?:课程)?(?:《("+LABEL+")》|“("+LABEL+")”|\"("+LABEL+")\")(?:课程)?的?");
    private static final Pattern PLAIN_TARGET = Pattern.compile(
        "^(?:把|给|将|为|对)(?:课程("+LABEL+"?)|("+LABEL+"?)课程)的?(?="+VERB+")");
    private static final Pattern CLAUSE = Pattern.compile(
        "(?:[,;。])?(?:然后再?|接着|再|同时|并且?|以及|和)(?="+VERB+")|[;。]|,(?!"+SAY+")(?="+VERB+")");
    private static final Pattern COURSE = Pattern.compile(MAKE+" *"+ONE+" *(?:新的?)?(?:课程|课) *,? *"+SAY+"? *(.+)");
    private static final Pattern NAMED_COURSE = Pattern.compile(MAKE+" *"+ONE+" *"+SAY+"? *(.+?)的? *(?:课程|课)");
    private static final Pattern DESCRIPTION = Pattern.compile("(?:课程)?(?:简介|描述) *"+RENAME+" *(.+)");
    private static final Pattern SET_DESCRIPTION = Pattern.compile("(?:设置|修改)(?:课程)?(?:简介|描述)(?:为|:)(.+)");
    private static final Pattern RENAME_COURSE = Pattern.compile("(?:课程)?(?:名|名字|名称)? *"+RENAME+" *(.+)");
    private static final Pattern EDIT_POINT = Pattern.compile("第 *("+NUM+") *章(?:节)?(?:的)?(?:名称|名字)? *"+RENAME+" *(.+)");
    private static final Pattern MOVE_POINT = Pattern.compile("第 *("+NUM+") *章(?:节)?(?:移到|移至|移动到|调到|调整到|挪到|放到)第 *("+NUM+") *章(?:节)?");
    private static final Pattern POINTS = Pattern.compile(ADD_VERB+" *(?:("+NUM+")个)?"+POINT+" *,? *"+SAY+"? *(.+)");
    private static final Pattern NAMED_POINTS = Pattern.compile(ADD_VERB+" *(.+?)(?:("+NUM+")个)?"+POINT);
    private static final Pattern ROOMS = Pattern.compile(MAKE+" *(?:("+NUM+")个)?空?(?:教学班|班级|班) *,? *"+SAY+"? *(.+)");
    private static final Pattern ROOM = Pattern.compile(MAKE+" *"+ONE+" *(?:空)?(.+班)");
    private static final Pattern BANK_NAME = Pattern.compile(MAKE+" *"+ONE+" *(?:空)?题库 *,? *"+SAY+"? *(.+)");
    private static final Pattern NAMED_BANK = Pattern.compile(MAKE+" *"+ONE+" *(?:空)?(.+?)题库");
    private static final Pattern OPEN = Pattern.compile("(?:发布|开放)(?:课程)?(?:给到|给|到|至|向)?(?:教学班|班级)?(.*)");
    private static final Pattern LINK = Pattern.compile("(?:关联|绑定)(?:已有|现有)?(?:教学班|班级)?(.*)");
    private static final Pattern NO_NAME = Pattern.compile(MAKE+" *"+ONE+" *(?:新的?)?(?:课程|课) *,? *"+SAY+"?");
    private static final Pattern ANSWER = Pattern.compile(SAY+" *(.+)");
    private static final Pattern NO_ITEM = Pattern.compile(
        "(?:"+ADD_VERB+"(?:"+NUM+"个)?"+POINT+"|"+MAKE+"(?:"+NUM+"个)?空?(?:教学班|班级|班|题库)),?"+SAY+"?");
    private static final Pattern MORE = Pattern.compile(
        "发布|关联|绑定|创建|开设|新建|改名|开放|再加|再建|添加|新增|修改|更名|再改|并且|还有|或者|而且|接着|然后|"
        + "设为|设置为|改成|改为|发给|执行|同时|顺便|顺带|再给|要做|转发|生成|叫做|命名为|取名|起名|"
        + "^(?:再|请你|帮我|顺便|立即|先|接着|同时)|^(?:课|课程|班级|空班|题库|章节|知识点|"+NUM+"[个门]|请|好吧|好的|好|嗯|继续|行|是|没错|创建好了)$");

    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).strip().replaceAll("[。.!]+$", "").strip()
            .replaceAll(" +", " ").replaceAll(" *([,、:;]) *", "$1");
    }

    private static String start(String text) {
        return text.replaceFirst("^(?:我想要?|我要|想要?|麻烦你?|请你?)? *(?:帮我|帮忙|给我|为我|替我)? *(?:现在|直接|再)? *", "");
    }

    static boolean missingName(String text) { return NO_NAME.matcher(start(text)).matches(); }

    static AssistantIntent parse(String text, boolean awaiting) {
        if(text.isBlank() || FORBIDDEN.matcher(text).find() || READ_ONLY.matcher(text).find()) return null;
        String body = start(text);
        var answer = ANSWER.matcher(body);
        if (awaiting && answer.matches()) {
            return new AssistantIntent(null,List.of(course(CREATE,answer.group(1))));
        }
        if (awaiting && body.matches("(?:《"+LABEL+"》|“"+LABEL+"”|\""+LABEL+"\")"))
            return new AssistantIntent(null,List.of(course(CREATE,body)));
        String target = null;
        var named = TARGET.matcher(body);
        boolean quoted=named.lookingAt();
        if (!quoted) named = PLAIN_TARGET.matcher(body);
        if (named.lookingAt()) {
            for(int i=1;i<=named.groupCount();i++)if(named.group(i)!=null)target=named.group(i).strip();
            if(quoted || !Set.of("这门","这个","当前","该","本","名称","名字","名","简介","描述").contains(target)
                && !target.matches("第"+NUM+"章(?:节)?"))body=body.substring(named.end()).strip();
            else target=null;
        }
        List<Tool> actions = new ArrayList<>();
        String[] parts = CLAUSE.split(body,-1);
        for (String part : parts) {
            String clause = part.strip().replaceFirst("^(?:再)?"+LEAD+"(?:它|该课程|这门课(?:程)?|当前课程|本课程)?的? *", "");
            if (!actions.isEmpty() && clause.matches(NUM+"个空班.*")) clause="建"+clause;
            Tool tool = parseClause(clause);
            if(tool==null && awaiting && parts.length==1 && target==null && !body.matches(VERB+".*")
                && body.matches(LABEL))
                tool=course(CREATE,body);
            if (tool == null || actions.size() >= 8
                || CREATE.equals(tool.action()) && (!actions.isEmpty() || target != null)
                || repeats(actions, tool)) return null;
            actions.add(tool);
        }
        // 跨课授权必须针对已存在的班级单独预览，不能把后半段静默丢弃。
        var result = new AssistantIntent(target, List.copyOf(actions));
        if (actions.size()>1 && result.accessChange())
            throw Problem.bad("请先单独完成课程配置，再分步关联或开放已有班级，每一步都要核对范围");
        if (result.creating() && result.has(EDIT))
            throw Problem.bad("请先创建课程和章节，再根据已保存的顺序修改章节");
        return result;
    }

    private static boolean repeats(List<Tool> actions, Tool next) {
        for(Tool prior:actions){
            if(prior.action().equals(next.action())){
                if(UPDATE.equals(next.action()) && Collections.disjoint(prior.arguments().keySet(),next.arguments().keySet()))continue;
                return true;
            }
            if(CREATE.equals(prior.action()) && UPDATE.equals(next.action()) && next.name()!=null)return true;
        }
        return false;
    }

    private static Tool parseClause(String text) {
        if(NO_NAME.matcher(text).matches() || NO_ITEM.matcher(text).matches())return null;
        var m = EDIT_POINT.matcher(text);
        if (m.matches()) return new Tool(EDIT, Map.of("index", ordinal(m.group(1)), "name", label(m.group(2),100)));
        m = MOVE_POINT.matcher(text);
        if (m.matches()) return new Tool(EDIT, Map.of("index", ordinal(m.group(1)), "position", ordinal(m.group(2))));
        m = DESCRIPTION.matcher(text);
        if (!m.matches()) m = SET_DESCRIPTION.matcher(text);
        if (m.matches()) {
            String description = CourseService.clean(unquote(m.group(1)), 1000);
            Problem.require(!MORE.matcher(description).find(),"请只填写简介内容");
            return new Tool(UPDATE, Map.of("description", description));
        }
        m = RENAME_COURSE.matcher(text);
        if (m.matches()) return course(UPDATE,m.group(1));
        m = COURSE.matcher(text);
        if (m.matches()) return course(CREATE,m.group(1));
        m = NAMED_COURSE.matcher(text);
        if (m.matches()) return course(CREATE,m.group(1));
        m = POINTS.matcher(text);
        if (m.matches()) return list(ADD,m.group(2),m.group(1));
        m = NAMED_POINTS.matcher(text);
        if (m.matches()) return list(ADD,m.group(1),m.group(2));
        m = BANK_NAME.matcher(text);
        if (m.matches()) return new Tool(BANK,Map.of("name",label(m.group(1),100)));
        m = NAMED_BANK.matcher(text);
        if (m.matches()) return new Tool(BANK,Map.of("name",label(m.group(1),100)));
        m = ROOMS.matcher(text);
        if (m.matches()) return list(CLASS,m.group(2),m.group(1));
        m = ROOM.matcher(text);
        if (m.matches()) return list(CLASS,m.group(1),null);
        m = OPEN.matcher(text);
        if (m.matches()) return switch (m.group(1).strip()) {
            case "全班","所有班级","全部班级","全部教学班","所有教学班" -> new Tool(PUBLISH,Map.of("scope","ALL"));
            case "" -> new Tool(PUBLISH, Map.of("scope","SELECT"));
            default -> list(PUBLISH,m.group(1),null);
        };
        m = LINK.matcher(text);
        if (m.matches()) {
            if(m.group(1).isBlank())return new Tool(BIND,Map.of());
            Tool rooms=list(BIND,m.group(1),null);
            return rooms.names().size()==1?new Tool(BIND,Map.of("name",rooms.names().getFirst())):rooms;
        }
        return null;
    }

    private static String unquote(String raw) {
        return raw.strip().replaceFirst("^(?:《(.+)》|“(.+)”|\"(.+)\")$", "$1$2$3");
    }

    private static String label(String raw, int max) {
        String value = CourseService.clean(unquote(raw),max);
        Problem.require(value.matches(LABEL) && !MORE.matcher(value).find(),"请分别说明名称和操作");
        return value;
    }

    private static Tool course(String action, String raw) {
        String name = label(raw,120).replaceFirst("^[cC] *语言", "C 语言");
        Problem.require(name.length()<=120,"课程名称过长");
        return new Tool(action,Map.of("name",name));
    }

    private static Tool list(String action, String raw, String count) {
        String[] parts = raw.split("[、,]|以及|和",-1);
        Problem.require(parts.length<=20 && (count==null || ordinal(count)==parts.length),"请逐项列出名称，数量需相符");
        List<String> names = Arrays.stream(parts).map(s -> label(s,ADD.equals(action)?100:80)).toList();
        Problem.require(names.stream().map(s->s.toLowerCase(Locale.ROOT)).distinct().count()==names.size(),"请去掉重复名称");
        return new Tool(action,Map.of("names",names));
    }

    private static int ordinal(String value) {
        int n;
        if(value.matches("[0-9]{1,2}"))n=Integer.parseInt(value);
        else if(value.matches("[一二三四五六七八九]?十[一二三四五六七八九]?")){
            int tens=value.indexOf("十");
            n=(tens==0?1:digit(value.substring(0,1)))*10;
            if(tens+1<value.length())n+=digit(value.substring(tens+1));
        }else n=digit(value);
        Problem.require(n>=1 && n<=99,"请使用 1 至 99 的数字标明章节或数量");
        return n;
    }

    private static int digit(String value) {
        return "两".equals(value)?2:value.length()==1?"一二三四五六七八九".indexOf(value)+1:0;
    }
}
