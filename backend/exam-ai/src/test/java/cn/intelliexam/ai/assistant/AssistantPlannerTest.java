package cn.intelliexam.ai.assistant;

import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.course.CourseService;
import cn.intelliexam.security.Actor;
import cn.intelliexam.security.Audit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.*;

import static cn.intelliexam.ai.assistant.AssistantController.*;
import static cn.intelliexam.ai.assistant.AssistantIntent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AssistantPlannerTest {
    private static final Instant NOW=Instant.parse("2026-11-01T13:30:21.123Z");
    private static final Set<String> GRANTS=Set.of("assistant.write","ai.teach","course.manage","question.manage");
    private final Db db=mock(Db.class);
    private final CourseAccess access=mock(CourseAccess.class);
    private final CourseService courses=mock(CourseService.class);
    private final Json json=new Json(JsonMapper.builder().build());
    private final Audit audit=mock(Audit.class);
    private final AssistantStore store=new AssistantStore(db,json,audit);
    private final AssistantPlanner planner=new AssistantPlanner(db,json,courses,access,store);
    private final Row session=new Row().with("id","session").with("courseId","10");
    private final Row action=new Row().with("id","action").with("sessionId","session").with("status","PARSING")
        .with("requestHash","request").with("expiresAt",NOW.plusSeconds(100));
    private final Row course=course(10,"物理","SHARED");
    private final Row one=room(101,"一班"), two=room(102,"二班");

    private static Row course(long id,String name,String visibility) {
        return new Row().with("id",String.valueOf(id)).with("name",name).with("visibility",visibility)
            .with("term","春季").with("timezone","Asia/Shanghai").with("description","").with("createdBy","7").with("version",1);
    }

    private static Row room(long id,String name) {
        return new Row().with("id",String.valueOf(id)).with("name",name).with("version",1).with("courseId","10")
            .with("origin","物理").with("term","春季").with("published",false);
    }

    private static void login(long id,String kind,Set<String> grants) {
        var actor=new Actor(id,"login",kind,kind,grants);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor,null,List.of()));
    }

    @BeforeEach void setup() {
        login(7L,"TEACHER",GRANTS);
        when(db.now()).thenReturn(NOW);
        when(courses.config("term")).thenReturn("春季");
        when(courses.config("timezone")).thenReturn("Asia/Shanghai");
        when(access.teacher(10L)).thenReturn(course);
        when(access.lock(10L)).thenReturn(course);
        when(db.list(contains("from course_teacher where"),eq(10L))).thenReturn(List.of(
            new Row().with("teacherId","7"),new Row().with("teacherId","8")));
        when(db.list(contains("from teaching_class"),any(Object[].class))).thenReturn(List.of(one,two));
        when(db.one(contains("from teaching_class"),any(Object[].class))).thenReturn(new Row().with("version",1));
        when(db.list(contains("from class_member"),eq(101L))).thenReturn(List.of(new Row().with("userId","501")));
        when(db.list(contains("from class_member"),eq(102L))).thenReturn(List.of(
            new Row().with("userId","501"),new Row().with("userId","502")));
        // 模拟动作行落盘与读回，包含数据库时间精度、原始计划 JSON 和回执。
        when(db.update(contains("update assistant_action"),any(Object[].class))).thenAnswer(call->{
            Object[] values=call.getArguments();
            action.with("status",values[1]).with("receipt",values[2]).with("proposal",values[3]);
            if(values[4]!=null)action.with("planHash",values[4]);
            if(values[5]!=null)action.with("expiresAt",values[5]);
            return 1;
        });
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private AssistantReceipt plan(String text) {
        AssistantIntent intent=parse(normalize(text),false);
        return planner.start(session,action,intent,null,planner.resolve(intent,10L,null));
    }

    @Test void roleAndPermissionAreBothMandatory() {
        assertEquals(7L,teacher().uid());
        for(String other:List.of("ADMIN","STUDENT")){
            login(7L,other,GRANTS);
            assertEquals(403,assertThrows(Problem.class,AssistantController::teacher).status());
        }
        for(String permission:List.of("assistant.write","ai.teach","course.manage")){
            var omitted=new HashSet<>(GRANTS);
            omitted.remove(permission);
            login(7L,"TEACHER",omitted);
            assertEquals(403,assertThrows(Problem.class,AssistantController::teacher).status());
        }
        login(7L,"TEACHER",Set.of("assistant.write","ai.teach","course.manage"));
        assertEquals(403,assertThrows(Problem.class,()->plan("建一个基础题库")).status());
        verifyNoInteractions(courses);
    }

    @Test void explicitTargetOverridesRecentButPageConflictHasNoAutomaticTarget() {
        Row other=course(11,"数学","PRIVATE");
        when(access.teacher(11)).thenReturn(other);
        when(db.list(contains("norm_name"),any(Object[].class))).thenReturn(List.of(other));
        var intent=parse("把《数学》改成微积分",false);
        var target=planner.resolve(intent,10L,null);
        assertEquals(11L,target.course());
        assertEquals(1,target.version());
        verify(access,never()).teacher(10);
        var conflict=planner.resolve(intent,10L,10L);
        assertNull(conflict.course());
        assertEquals(List.of(other,course),conflict.choices());
        assertNull(planner.resolve(parse("改成微积分",false),10L,11L).course());
        verifyNoInteractions(courses);
    }

    @Test void modelLatencyCannotSilentlyRetargetAChangedCourse() {
        var intent=parse("改成数学",false);
        var before=planner.resolve(intent,10L,null);
        course.with("version",2).with("visibility","PRIVATE");
        assertEquals("EXPIRED",planner.start(session,action,intent,null,before).status());
        verify(courses,never()).update(anyLong(),any());
    }

    @Test void sharedUpdateRequiresPlanReviewAndUsesCourseService() {
        AssistantReceipt card=plan("把课程名称改成大学物理");
        assertEquals("PENDING_CONFIRMATION",card.status());
        assertTrue(card.plan().steps().getLast().contains("物理 → 大学物理"));
        assertTrue(card.plan().visibility().contains("任课教师 2 人"));
        assertEquals(NOW.plusSeconds(300),card.plan().expiresAt());
        assertEquals(card,json.read(action.str("receipt"),AssistantReceipt.class));
        assertEquals(card,planner.review(action,card));
        verify(courses,never()).update(anyLong(),any());
        var updated=course(10,"大学物理","SHARED").with("version",2);
        when(courses.update(eq(10L),any())).thenAnswer(call->{
            when(access.teacher(10L)).thenReturn(updated);
            return updated;
        });
        AssistantReceipt result=planner.confirm(session,action);
        assertEquals("SUCCEEDED",result.status());
        assertEquals("已将《物理》改名为《大学物理》。",result.message());
        assertEquals("大学物理",result.resources().getFirst().name());
        assertNull(action.get("proposal"));
        verify(courses).update(10L,new CourseService.Info("大学物理","春季","","Asia/Shanghai",1));
        verify(audit).record(eq("ASSISTANT_SUCCEEDED"),eq("action"),contains(action.str("planHash")));
    }

    @Test void confirmationDeadlineIsExclusive() {
        AssistantReceipt card=plan("改名为大学物理");
        when(db.now()).thenReturn(card.plan().expiresAt());
        assertEquals("EXPIRED",planner.confirm(session,action).status());
        verify(courses,never()).update(anyLong(),any());
        assertNull(action.get("proposal"));
    }

    @Test void pendingAuthorizationRevocationDoesNotExposePriorPlan() {
        AssistantReceipt card=plan("改名为大学物理");
        when(access.teacher(10L)).thenThrow(Problem.missing());
        AssistantReceipt expired=planner.review(action,card);
        assertEquals("EXPIRED",expired.status());
        assertNull(expired.plan());
        assertTrue(expired.resources().isEmpty());
        verify(courses,never()).update(anyLong(),any());
    }

    @Test void planBindsActorSessionActionRequestPayloadPreviewAndDeadline() {
        var card=plan("改名为大学物理");
        var snapshot=new AssistantPlanner.Impact(course,List.of(),List.of(
            new Row().with("teacherId","7"),new Row().with("teacherId","8")),
            List.of(),List.of(),0,"春季","Asia/Shanghai",List.of());
        assertTrue(store.intact(action,snapshot));
        for(String field:List.of("id","sessionId","requestHash","proposal","receipt","planHash")){
            Object saved=action.get(field);
            action.with(field,saved+" ");
            assertFalse(store.intact(action,snapshot),field);
            action.with(field,saved);
        }
        action.with("expiresAt",card.plan().expiresAt().plusMillis(1));
        assertFalse(store.intact(action,snapshot));
        action.with("expiresAt",card.plan().expiresAt());
        login(8L,"TEACHER",GRANTS);
        assertFalse(store.intact(action,snapshot));
    }

    @Test void exactClassScopeAndMembershipMatterEvenAtSameCount() {
        AssistantReceipt card=plan("把它发布给全班");
        assertEquals(2,card.plan().classes().size());
        assertEquals(2,card.plan().memberCount());
        assertEquals("不额外发送通知",card.plan().notification());
        assertFalse(json.write(card).contains("501"));
        assertEquals(card,planner.review(action,card));
        // 名单交换，班级版本与总人数刻意不变，仍须拒绝旧卡。
        when(db.list(contains("from class_member"),eq(101L))).thenReturn(List.of(new Row().with("userId","502")));
        assertEquals("EXPIRED",planner.confirm(session,action).status());
        verify(courses,never()).publish(anyLong(),anyList(),anyInt());
    }

    @Test void namedClassNeverExpandsToOtherClasses() {
        AssistantReceipt card=plan("发布给一班");
        assertEquals(1,card.plan().memberCount());
        assertEquals(1,card.plan().classes().size());
        assertEquals("SUCCEEDED",planner.confirm(session,action).status());
        verify(courses).publish(10L,List.of(101L),1);
        verify(courses,never()).bind(anyLong(),anyLong());
    }

    @Test void missingOrDuplicateRoomNeedsClarification() {
        AssistantReceipt missing=plan("发布给三班");
        assertEquals("CLARIFY",missing.status());
        assertTrue(missing.choices().isEmpty());
        when(db.list(contains("from teaching_class"),any(Object[].class))).thenReturn(List.of(one,two,room(103,"一班")));
        AssistantReceipt duplicate=plan("发布给一班");
        assertEquals("CLARIFY",duplicate.status());
        assertEquals(List.of("room:101","room:103"),duplicate.choices().stream().map(AssistantChoice::value).toList());
        verify(courses,never()).publish(anyLong(),anyList(),anyInt());
    }

    @Test void lostReceiptRowAbortsSuccessAudit() {
        when(db.update(contains("update assistant_action"),any(Object[].class))).thenReturn(0);
        assertEquals(404,assertThrows(Problem.class,()->store.save(AssistantReceipt.note("action","SUCCEEDED","完成"),null,null)).status());
        verifyNoInteractions(audit);
    }
}
