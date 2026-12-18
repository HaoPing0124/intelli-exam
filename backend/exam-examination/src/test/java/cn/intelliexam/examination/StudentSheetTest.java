package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class StudentSheetTest {
    private final Json json=new Json(JsonMapper.builder().build());
    private final PaperCacheSettings settings=new PaperCacheSettings(
        PaperCacheSettings.Mode.TWO_LEVEL,8192,Duration.ofMinutes(1),2,Duration.ofSeconds(1),true);
    private String payload;
    private final PaperRedis redis=new PaperRedis(null){
        @Override String get(long id,long remaining){return payload;}
        @Override void put(long id,String value,long remaining){payload=value;}
        @Override boolean acquire(long id,String token,int max){return true;}
        @Override void release(String token){}
        @Override void invalidate(long id){payload=null;}
    };
    private final PaperCache cache=new PaperCache(settings,redis,new SimpleMeterRegistry());

    private static class Data extends Db {
        int loads;
        int total=1;
        String allocated;
        Data(){super(null);}
        @Override public List<Row> list(String sql,Object... args){
            if(sql.contains("h.question_count")){
                loads++;
                assertTrue(sql.contains("h.state='PUBLISHED'"));
                assertTrue(sql.contains("v.review_status='APPROVED'"));
                return List.of(new Row().with("questionCount",total).with("id","21").with("sectionId","31")
                    .with("sectionTitle","单选").with("kind","SINGLE").with("stem","请选择").with("points","4.00")
                    .with("correctJson","PRIVATE").with("rubricJson","PRIVATE").with("explanation","PRIVATE")
                    .with("referenceText","PRIVATE").with("creditPointId","PRIVATE"));
            }
            if(sql.contains("o.content"))return List.of(new Row().with("id","21").with("content","甲"),
                new Row().with("id","21").with("content","乙"));
            if(sql.contains("o.option_id"))return List.of(new Row().with("id","21").with("optionId","PRIVATE_correct"),
                new Row().with("id","21").with("optionId","PRIVATE_wrong"));
            if(sql.contains("question_attachment"))return List.of(new Row().with("id","21").with("fileId","81"));
            if(sql.contains("attempt_question")){
                boolean reversed=args[0].equals(1L);
                return List.of(new Row().with("id","90").with("paperQuestionId","21")
                    .with("optionOrderJson",reversed?"[\"PRIVATE_wrong\",\"PRIVATE_correct\"]":"[\"PRIVATE_correct\",\"PRIVATE_wrong\"]")
                    .with("selectedJson","[\"PRIVATE_correct\"]").with("marked",true));
            }
            if(sql.contains("from exam where status=")){
                if("ACTIVE".equals(args[0]))return List.of();
                return List.of(new Row().with("id","55").with("startsAt",Instant.EPOCH)
                    .with("paperVersionId","5").with("remaining",1234L));
            }
            throw new AssertionError(sql);
        }
        @Override public void batch(String sql,List<Object[]> rows){allocated=(String)rows.getFirst()[3];}
    }
    private final Data db=new Data();
    private final StudentSheet sheets=new StudentSheet(db,json,cache);

    @Test void warmupSharesOnlyAllowedFieldsAndEachAttemptUsesItsOwnOrder(){
        new PaperWarmup(db,settings,sheets,cache).warm();
        var warmed=payload;
        assertNotNull(warmed);
        assertFalse(warmed.contains("PRIVATE"));
        assertEquals(Set.of("versionId","items"),json.object(warmed).keySet());
        var item=(java.util.Map<?,?>)((List<?>)json.object(warmed).get("items")).getFirst();
        assertEquals(Set.of("id","sectionId","sectionTitle","kind","stem","points","options","fileIds"),item.keySet());
        assertEquals(List.of("甲","乙"),item.get("options"));
        var prepared=sheets.read(5,1234);
        sheets.allocate(1,prepared,false,false);
        assertEquals(List.of("PRIVATE_correct","PRIVATE_wrong"),json.strings(db.allocated));
        var first=sheets.personalized(1,prepared).getFirst();
        var second=sheets.personalized(2,sheets.read(5,1234)).getFirst();
        assertEquals(List.of("opt_2"),first.get("selectedOptionIds"));
        assertEquals(List.of("opt_1"),second.get("selectedOptionIds"));
        assertEquals(List.of(new StudentSheet.Choice("opt_1","乙"),new StudentSheet.Choice("opt_2","甲")),first.get("options"));
        assertFalse(json.write(first).contains("PRIVATE"));
        assertEquals(warmed,payload);
        assertEquals(1,db.loads);
    }

    @Test void partialReviewNeverCreatesSheet(){
        db.total=2;
        assertEquals(404,assertThrows(Problem.class,()->sheets.read(5,1234)).status());
        assertNull(payload);
    }

    @Test void validJsonWithMissingOptionGetsReplacedFromMysql(){
        sheets.warm(5,1234);
        var valid=payload;
        cache.evict(5);
        payload=valid.replace("\"甲\",\"乙\"","\"甲\"");
        assertNotEquals(valid,payload);
        assertEquals(List.of("甲","乙"),sheets.read(5,1234).sheet().items().getFirst().options());
        assertEquals(2,db.loads);
        assertEquals(valid,payload);
    }
}
