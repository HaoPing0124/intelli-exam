package cn.intelliexam.ai.assistant;

import cn.intelliexam.common.*;
import cn.intelliexam.course.*;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Component;

import java.util.*;

import static cn.intelliexam.ai.assistant.AssistantController.*;
import static cn.intelliexam.ai.assistant.AssistantIntent.*;

@Component
record AssistantPlanner(Db db, Json json, CourseService courses, CourseAccess access, AssistantStore store) {
    record Target(Long course, Integer version, List<Row> choices) {}

    record Draft(AssistantIntent intent, Long course, Integer version, Long room, boolean separate, String term) {
        Draft target(Row row) { return new Draft(intent,row.id(),row.num("version"),room,separate,term); }
        Draft select(long id) { return new Draft(intent,course,version,id,separate,term); }
        Tool first() { return intent.first(); }
    }

    /** 网关计费、手工预填和写入使用同一种对象解析。页面引用不提供权限。 */
    Target resolve(AssistantIntent intent, Long recent, Long page) {
        if(intent.has(BANK))Actor.require("question.manage");
        if(intent.creating())return new Target(null,null,List.of());
        Row course;
        if(intent.target()!=null){
            List<Row> named=targets(CourseService.normalized(intent.target()),null);
            if(named.size()!=1)return new Target(null,null,named);
            course=access.teacher(named.getFirst().id());
        }else if(recent!=null || page!=null){
            course=access.teacher(recent==null?page:recent);
        }else return new Target(null,null,targets(null,null));
        if(page!=null && page!=course.id())return new Target(null,null,List.of(course,access.teacher(page)));
        if(intent.accessChange())access.owner(course);
        return new Target(course.id(),course.num("version"),List.of());
    }

    AssistantReceipt start(Row s, Row action, AssistantIntent intent, Long page, Target before) {
        if(page!=null)access.teacher(page);
        Long recent=s.get("courseId")==null?null:s.id("courseId");
        Target target=resolve(intent,recent,page);
        Draft draft=new Draft(intent,target.course(),target.version(),null,false,courses.config("term"));
        if(intent.creating()){
            List<Row> rows=duplicates(draft);
            if(!rows.isEmpty()){
                List<AssistantChoice> options=new ArrayList<>();
                for(Row row:rows)options.add(new AssistantChoice("open:"+row.str("id"),"打开 "+label(row)));
                options.add(new AssistantChoice("separate","仍另建同名课程"));
                return clarify(action,draft,"当前学期有同名课程。打开已有课程不会执行其他动作。",options);
            }
        }else if(target.course()==null){
            var rows=target.choices();
            return clarify(action,draft,rows.isEmpty()?"找不到可管理课程，请检查名称和授课权限。":"请选择本次要操作的课程。",
                rows.stream().map(r->new AssistantChoice("course:"+r.str("id"),label(r))).toList());
        }else if(!before.equals(target))return store.expired(action);
        return prepare(s,action,draft,false);
    }

    private List<Row> duplicates(Draft draft) {
        return targets(CourseService.normalized(draft.first().name()),draft.term());
    }

    private List<Row> targets(String key, String term) {
        return db.list("""
            select c.id,c.name,c.term,c.version from course c join course_teacher t on c.id=t.course_id
            where t.teacher_id=? and c.visibility<>'ARCHIVED' and (? is null or c.norm_name=?)
              and (? is null or c.term=?) order by c.id desc limit 30
            """,Actor.userId(),key,key,term,term);
    }

    private static String label(Row row) {
        return "《"+row.str("name")+"》 "+row.str("term")+" #"+row.str("id");
    }

    private AssistantReceipt clarify(Row action, Draft draft, String message, List<AssistantChoice> choices) {
        AssistantReceipt receipt=new AssistantReceipt(action.str("id"),"CLARIFY",message+" 尚未写入。",
            List.of(),choices,null,null,TraceFilter.id());
        if(choices.isEmpty())return store.save(receipt,null,null);
        return store.propose(action,receipt,draft,choiceSnapshot(draft,choices));
    }

    /** 选项也受版本和权限约束，避免从旧页对已改名的同一 ID 直接写入。 */
    private Object choiceSnapshot(Draft draft, List<AssistantChoice> choices) {
        if(draft.intent().has(BANK))Actor.require("question.manage");
        Set<Long> ids=new TreeSet<>();
        if(draft.course()!=null)ids.add(draft.course());
        boolean selectingRoom=false;
        for(AssistantChoice option:choices){
            String value=option.value();
            if(value.startsWith("course:")||value.startsWith("open:"))
                ids.add(Long.parseLong(value.substring(value.indexOf(':')+1)));
            if(value.startsWith("room:"))selectingRoom=true;
        }
        List<Row> courses=new ArrayList<>();
        for(long course:ids)courses.add(access.teacher(course));
        return List.of(courses,selectingRoom?rooms(draft.course(),draft.intent().has(BIND)):List.of(),
            draft.intent().creating()?duplicates(draft):List.of());
    }

    /** 查询或重放旧回执前也复核授权。撤权只能令旧卡失效，不返回旧目标及人员范围。 */
    AssistantReceipt review(Row action, AssistantReceipt receipt) {
        if(action.get("proposal")==null)return receipt;
        try{
            Draft draft=json.read(action.str("proposal"),Draft.class);
            if(draft.intent().has(BANK))Actor.require("question.manage");
            Object snapshot;
            if("CLARIFY".equals(receipt.status()))snapshot=choiceSnapshot(draft,receipt.choices());
            else{
                Row course=draft.intent().creating()?new Row():access.teacher(draft.course());
                if(draft.intent().accessChange())access.owner(course);
                List<Row> selected=affected(draft,course);
                if(draft.intent().accessChange()){
                    if(selected.isEmpty())return store.expired(action);
                    for(long source:sources(selected))access.owner(access.teacher(source));
                }
                snapshot=impact(draft,course,selected,false);
            }
            return store.intact(action,snapshot)?receipt:store.expired(action);
        }catch(Problem e){
            if(e.status()==403 || e.status()==404)return store.expired(action);
            throw e;
        }
    }

    AssistantReceipt choose(Row s, Row action, AssistantReceipt receipt, String choice) {
        Draft draft=json.read(action.str("proposal"),Draft.class);
        if(choice.equals("separate")){
            if(!store.intact(action,choiceSnapshot(draft,receipt.choices())))return store.expired(action);
            return prepare(s,action,new Draft(draft.intent(),null,null,null,true,draft.term()),false);
        }
        String[] parts=choice.split(":",2);
        if(parts[0].equals("room"))return prepare(s,action,draft.select(Long.parseLong(parts[1])),false);
        long key=parts[0].equals("open")||parts[0].equals("course")?Long.parseLong(parts[1]):draft.course();
        Row course=access.lock(key);
        if(!store.intact(action,choiceSnapshot(draft,receipt.choices())))return store.expired(action);
        return switch(parts[0]){
            case "open" -> opened(s,action,course,List.of(resource("course",course)));
            case "course" -> prepare(s,action,draft.target(course),false);
            case "position" -> {
                if(!parts[1].equals(digest(points(course.id()))))yield store.expired(action);
                yield prepare(s,action,draft,true);
            }
            case "existing","copy" -> {
                Tool first=draft.first();
                Row item=existing(course.id(),first);
                if(item==null || !item.str("id").equals(parts[1]))yield store.expired(action);
                String type=switch(first.action()){case ADD -> "chapter";case CLASS -> "class";default -> "bank";};
                if(parts[0].equals("existing"))yield opened(s,action,course,List.of(resource("course",course),resource(type,item)));
                Tool copy=copy(first,item.str("name"));
                yield prepare(s,action,new Draft(new AssistantIntent(null,List.of(copy)),key,course.num("version"),
                    null,false,draft.term()),false);
            }
            default -> throw Problem.bad("选项无效");
        };
    }

    private AssistantReceipt opened(Row s, Row action, Row course, List<AssistantResource> resources) {
        remember(s,course.id(),false);
        return store.save(new AssistantReceipt(action.str("id"),"INFO","已定位已有对象，未写入。",
            resources,List.of(),null,null,TraceFilter.id()),null,null);
    }

    AssistantReceipt confirm(Row s, Row action) {
        return prepare(s,action,json.read(action.str("proposal"),Draft.class),true);
    }

    private List<Row> points(long id) {
        return db.list("""
            select id,name,sort_no,version from knowledge_point where course_id=? and parent_id is null
            order by sort_no,id
            """,id);
    }

    private String digest(Object value) { return Crypto.digest(json.write(value)); }

    private void remember(Row s, long course, boolean knownOrder) {
        String previous=Objects.equals(s.str("courseId"),String.valueOf(course))?s.str("chapterDigest"):null;
        String order=knownOrder?digest(points(course)):previous;
        db.update("update assistant_session set course_id=?,chapter_digest=? where id=?",course,order,s.str("id"));
    }

    private List<Row> rooms(long id, boolean bind) {
        if(bind)return db.list("""
            select t.id,t.name,t.course_id,t.version,c.name as origin,c.term,c.version as origin_version
            from teaching_class t join course c on c.id=t.course_id
            join course_teacher ct on ct.course_id=c.id and ct.teacher_id=c.created_by
            where c.created_by=? and c.visibility<>'ARCHIVED'
            and not exists(select 1 from course_class b where b.class_id=t.id and b.course_id=?)
            order by t.id
            """,Actor.userId(),id);
        return db.list("""
            select t.id,t.name,t.course_id,t.version,if(ct.teacher_id is null,null,c.name) as origin,
            if(ct.teacher_id is null,null,c.term) as term,c.version as origin_version,b.published
            from teaching_class t join course_class b on b.class_id=t.id join course c on c.id=t.course_id
            left join course_teacher ct on ct.course_id=c.id and ct.teacher_id=? and c.visibility<>'ARCHIVED'
            where b.course_id=? order by t.id
            """,Actor.userId(),id);
    }

    private static String roomLabel(Row row) {
        String origin=row.get("origin")==null?"":"（"+row.str("origin")+" "+row.str("term")+"）";
        return row.str("name")+" #"+row.str("id")+origin;
    }

    private static Set<Long> sources(List<Row> selected) {
        Set<Long> result=new TreeSet<>();
        selected.forEach(r->result.add(r.id("courseId")));
        return result;
    }

    static List<Row> selectRooms(Draft draft, List<Row> rows) {
        Tool tool=draft.first();
        if(draft.room()!=null)return rows.stream().filter(r->r.id()==draft.room()).toList();
        if("ALL".equals(tool.arg("scope")))return rows;
        if(tool.name()==null&&!tool.arguments().containsKey("names"))return List.of();
        List<String> names=tool.name()!=null?List.of(tool.name()):tool.names();
        List<Row> selected=new ArrayList<>();
        for(String name:names){
            var found=rows.stream().filter(r->name.equalsIgnoreCase(r.str("name"))).toList();
            if(found.size()!=1)return List.of();
            selected.add(found.getFirst());
        }
        return selected;
    }

    private AssistantReceipt askRoom(Row action, Draft draft, List<Row> options) {
        boolean bind=draft.intent().has(BIND);
        if(options.isEmpty())return clarify(action,draft,bind?"没有可关联的教学班。":"课程尚未关联班级，请先创建或关联教学班。",List.of());
        Tool tool=draft.first();
        String name=tool.name();
        if(tool.arguments().containsKey("names")){
            if(tool.names().size()>1)return clarify(action,draft,"指定班级有重名或不在可用范围，请逐班核对。",List.of());
            name=tool.names().getFirst();
        }
        if(name!=null){
            String requested=name;
            options=options.stream().filter(r->requested.equalsIgnoreCase(r.str("name"))).toList();
        }
        if(options.isEmpty())return clarify(action,draft,"找不到可用的指定班级，请核对班级名称和授权。",List.of());
        return clarify(action,draft,"请选择一个教学班，选好后还需确认范围。",options.stream().limit(50)
            .map(r->new AssistantChoice("room:"+r.str("id"),roomLabel(r))).toList());
    }

    private Row existing(long course, Tool tool) {
        String query=switch(tool.action()){
            case ADD -> "select id,name from knowledge_point where parent_id is null and course_id=? and name=?";
            case CLASS -> "select id,name from teaching_class where course_id=? and name=?";
            case BANK -> "select id,name from question_bank where course_id=? and name=?";
            default -> null;
        };
        if(query==null || tool.name()==null&&tool.names().size()!=1)return null;
        return db.find(query,course,tool.name()==null?tool.names().getFirst():tool.name()).orElse(null);
    }

    private static Tool copy(Tool tool, String original) {
        int limit=CLASS.equals(tool.action())?80:100;
        String next=original.substring(0,Math.min(original.length(),limit-3))+"(2)";
        return new Tool(tool.action(),BANK.equals(tool.action())?Map.of("name",next):Map.of("names",List.of(next)));
    }

    private List<Row> affected(Draft draft, Row course) {
        if(draft.intent().creating())return List.of();
        if(draft.intent().accessChange())return selectRooms(draft,rooms(course.id(),draft.intent().has(BIND)));
        if(!"PUBLISHED".equals(course.str("visibility")))return List.of();
        return rooms(course.id(),false).stream().filter(r->r.yes("published")).toList();
    }

    record Impact(Row course, List<Row> points, List<Row> teachers, List<Row> classes, List<String> rosters,
                  int members, String term, String timezone, List<Row> duplicates) {}

    /** 每班分别摘要，避免总人数相同、学生换班或跨班重复掩盖名单变化。绝不将名单发给模型。 */
    private Impact impact(Draft draft, Row course, List<Row> selected, boolean lock) {
        boolean creating=draft.intent().creating();
        List<Row> teachers=creating?List.of():db.list(
            "select teacher_id from course_teacher where course_id=? order by teacher_id",course.id());
        Set<String> members=new HashSet<>();
        List<String> rosters=new ArrayList<>();
        for(Row room:selected.stream().sorted(Comparator.comparingLong(Row::id)).toList()){
            if(lock){
                Row locked=db.one("select version from teaching_class where id=? for update",room.id());
                if(locked.num("version")!=room.num("version"))throw Problem.conflict("班级已变化，请重新预览");
            }
            List<Row> users=db.list("select user_id from class_member where class_id=? order by user_id"+(lock?" for share":""),room.id());
            users.forEach(u->members.add(u.str("userId")));
            rosters.add(digest(List.of(room.id(),users)));
        }
        return new Impact(course,creating?List.of():points(course.id()),teachers,selected,rosters,members.size(),
            creating?courses.config("term"):course.str("term"),creating?courses.config("timezone"):course.str("timezone"),
            creating?duplicates(draft):List.of());
    }

    private AssistantReceipt prepare(Row s, Row action, Draft draft, boolean relocated) {
        boolean confirming="PENDING_CONFIRMATION".equals(action.str("status"));
        AssistantIntent intent=draft.intent();
        boolean creating=intent.creating(), scope=intent.accessChange();
        if(!creating&&draft.course()==null)throw Problem.denied();
        if(intent.has(BANK))Actor.require("question.manage");
        if(creating&&!courses.config("term").equals(draft.term()))return store.expired(action);

        // 跨课关联先按课程 ID 升序加锁，再复读关联关系，最后才锁定班级及名单。
        List<Row> chosen=List.of();
        if(scope){
            access.owner(access.teacher(draft.course()));
            List<Row> options=rooms(draft.course(),intent.has(BIND));
            chosen=selectRooms(draft,options);
            if(chosen.isEmpty()){
                if(confirming||draft.room()!=null)return store.expired(action);
                return askRoom(action,draft,options);
            }
            if(chosen.size()>100)throw Problem.conflict("请分批选择班级");
        }
        Set<Long> locks=sources(chosen);
        if(!creating)locks.add(draft.course());
        Row course=new Row();
        for(long key:locks){
            Row locked=access.lock(key);
            if(scope)access.owner(locked);
            if(key==draft.course())course=locked;
        }
        if(!creating && course.num("version")!=draft.version())return store.expired(action);
        List<Row> selected=affected(draft,course);
        if(scope&&!chosen.equals(selected))return store.expired(action);
        if(!creating&&!confirming&&intent.actions().size()==1){
            Row item=existing(course.id(),draft.first());
            if(item!=null){
                Tool copy=copy(draft.first(),item.str("name"));
                String name=copy.name()==null?copy.names().getFirst():copy.name();
                return clarify(action,draft,"已有同名对象，请选择。",List.of(
                    new AssistantChoice("existing:"+item.str("id"),"打开 "+item.str("name")),
                    new AssistantChoice("copy:"+item.str("id"),"另建 "+name)));
            }
        }

        List<Row> chapters=creating?List.of():points(course.id());
        boolean knownOrder=creating || chapters.isEmpty() ||
            (course.str("id").equals(s.str("courseId"))&&digest(chapters).equals(s.str("chapterDigest")));
        if(intent.has(EDIT)){
            Tool tool=intent.actions().stream().filter(t->EDIT.equals(t.action())).findFirst().orElseThrow();
            int index=tool.number("index");
            if(index>chapters.size()||tool.name()==null&&tool.number("position")>chapters.size())
                throw Problem.conflict("章节位置超出范围，请核对排序");
            if(!relocated&&!knownOrder)
                return clarify(action,draft,"请核对当前章节位置。",List.of(new AssistantChoice("position:"+digest(chapters),
                    "第 "+index+" 章「"+chapters.get(index-1).str("name")+"」")));
        }

        boolean preview=scope || intent.actions().size()>1 ||
            !creating&&(!"PRIVATE".equals(course.str("visibility")) || course.id("createdBy")!=Actor.userId());
        if(preview){
            Impact impact=impact(draft,course,selected,true);
            if(confirming){
                if(!store.intact(action,impact))return store.expired(action);
            }else{
                List<String> steps=new ArrayList<>();
                if(!creating)steps.add(label(course));
                for(Tool tool:intent.actions())steps.add(step(tool,course,chapters,false));
                String visibility=creating?"新增私有草稿，学期 "+draft.term():
                    course.str("visibility")+(intent.has(PUBLISH)?" → 对选定班级开放":"，可见范围不变")+
                    "，任课教师 "+impact.teachers().size()+" 人";
                AssistantPlan plan=new AssistantPlan(steps,selected.stream().map(AssistantPlanner::roomLabel).toList(),
                    impact.members(),visibility,"不额外发送通知",db.now().plusSeconds(300));
                AssistantReceipt receipt=new AssistantReceipt(action.str("id"),"PENDING_CONFIRMATION","请确认以下全部操作，当前尚未写入。",
                    List.of(),List.of(),plan,null,TraceFilter.id());
                return store.propose(action,receipt,draft,impact);
            }
        }else if(confirming)return store.expired(action);
        if(!db.now().isBefore(action.time("expiresAt")))return store.expired(action);
        return execute(s,action,draft,course,chapters,selected,knownOrder||intent.has(EDIT));
    }

    private static String step(Tool tool, Row course, List<Row> chapters, boolean receipt) {
        if(!receipt && UPDATE.equals(tool.action()) && tool.name()!=null)
            return "课程改名："+course.str("name")+" → "+tool.name();
        return switch(tool.action()){
            case CREATE -> "新建私有课程《"+tool.name()+"》";
            case UPDATE -> tool.name()!=null?"将《"+course.str("name")+"》改名为《"+tool.name()+"》":
                course.isEmpty() || course.str("description")==null || course.str("description").isBlank()?
                    "将课程简介设为「"+tool.arg("description")+"」":
                    "将课程简介从「"+course.str("description")+"」改为「"+tool.arg("description")+"」";
            case ADD -> "按顺序添加 "+tool.names().size()+" 个一级章节："+String.join("、",tool.names());
            case CLASS -> "创建空班："+String.join("、",tool.names());
            case BANK -> "创建空题库："+tool.name();
            case BIND -> "关联所选教学班，暂不开放";
            case PUBLISH -> "向所选教学班开放课程";
            case EDIT -> "将第 "+tool.number("index")+" 章「"+chapters.get(tool.number("index")-1).str("name")+"」"+
                (tool.name()!=null?"改为「"+tool.name()+"」":"移至第 "+tool.number("position")+" 章");
            default -> throw Problem.denied();
        };
    }

    private static AssistantResource resource(String type, Row row) {
        boolean course="course".equals(type);
        return new AssistantResource(type,row.str("id"),row.str("name"),
            course?row.str("term"):null,course?row.str("visibility"):null);
    }

    private AssistantReceipt execute(Row s, Row action, Draft draft, Row course, List<Row> chapters, List<Row> rooms, boolean knownOrder) {
        List<AssistantResource> resources=new ArrayList<>();
        List<String> steps=new ArrayList<>();
        for(Tool tool:draft.intent().actions()){
            steps.add(step(tool,course,chapters,true));
            switch(tool.action()){
                case CREATE -> course=courses.create(new CourseService.Info(tool.name(),draft.term(),null,null,null),draft.separate());
                case UPDATE -> course=courses.update(course.id(),new CourseService.Info(
                    Objects.requireNonNullElse(tool.name(),course.str("name")),course.str("term"),
                    Objects.requireNonNullElse(tool.arg("description"),course.str("description")),course.str("timezone"),course.num("version")));
                case ADD -> {
                    for(String name:tool.names())resources.add(resource("chapter",courses.point(course.id(),null,name,null,null,null)));
                }
                case CLASS -> {
                    for(String name:tool.names())resources.add(resource("class",courses.createClass(course.id(),name)));
                }
                case BANK -> resources.add(resource("bank",courses.bank(course.id(),tool.name())));
                case EDIT -> resources.add(resource("chapter",edit(course.id(),chapters,tool)));
                case BIND -> {
                    for(Row room:rooms)courses.bind(course.id(),room.id());
                }
                case PUBLISH -> courses.publish(course.id(),rooms.stream().map(Row::id).toList(),course.num("version"));
                default -> throw Problem.denied();
            }
            course=access.teacher(course.id());
        }
        if(draft.intent().accessChange())rooms.forEach(room->resources.add(resource("class",room)));
        resources.addFirst(resource("course",course));
        remember(s,course.id(),knownOrder);
        String message="已"+String.join("，",steps)+"。";
        if(draft.intent().creating())message+="你是负责人，尚未添加学生或发布。";
        String hash="PENDING_CONFIRMATION".equals(action.str("status"))?action.str("planHash"):
            digest(List.of(Actor.userId(),s.str("id"),action.str("id"),draft));
        return store.save(new AssistantReceipt(action.str("id"),"SUCCEEDED",message,resources,List.of(),null,null,TraceFilter.id()),null,hash);
    }

    private Row edit(long course, List<Row> chapters, Tool tool) {
        var sorted=new ArrayList<>(chapters);
        Row point=sorted.remove(tool.number("index")-1);
        if(tool.name()!=null)return courses.point(course,point.id(),tool.name(),null,point.num("sortNo"),point.num("version"));
        sorted.add(tool.number("position")-1,point);
        for(int i=0;i<sorted.size();i++){
            Row item=sorted.get(i);
            if(item.num("sortNo")!=i+1)courses.point(course,item.id(),item.str("name"),null,i+1,item.num("version"));
        }
        return point;
    }
}
