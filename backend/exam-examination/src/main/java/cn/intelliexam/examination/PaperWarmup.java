package cn.intelliexam.examination;

import cn.intelliexam.common.Db;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class PaperWarmup {
    private static final int BATCH=8;
    private record Cursor(Instant started,long id){}
    private final Map<String,Cursor> cursors=new HashMap<>();
    private final Db db;
    private final PaperCacheSettings settings;
    private final StudentSheet sheets;
    private final PaperCache cache;

    PaperWarmup(Db db,PaperCacheSettings settings,StudentSheet sheets,PaperCache cache){
        this.db=db;
        this.settings=settings;
        this.sheets=sheets;
        this.cache=cache;
    }

    @Scheduled(fixedDelayString="${ie.paper-cache.warm-delay-ms:15000}")
    void warm(){
        if(settings.mode()==PaperCacheSettings.Mode.OFF||!settings.warmup())return;
        // 各实例都预热自己的 L1。分开扫描两个状态，保证正在进行的场次不会挤占待开考批次。
        batch("SCHEDULED");
        batch("ACTIVE");
    }

    private void batch(String status){
        var cursor=cursors.getOrDefault(status,new Cursor(Instant.EPOCH,0));
        var rows=db.list("""
            select id,starts_at,paper_version_id,timestampdiff(second,utc_timestamp(3),ends_at) as remaining
            from exam where status=? and starts_at<=utc_timestamp(3)+interval 5 minute
            and (starts_at>? or (starts_at=? and id>?)) and ends_at>utc_timestamp(3)
            order by starts_at,id limit ?
            """,status,cursor.started(),cursor.started(),cursor.id(),BATCH);
        for(var row:rows){
            try{
                sheets.warm(row.id("paperVersionId"),row.id("remaining"));
                cache.count("warmup","success");
            }catch(RuntimeException ex){cache.count("warmup","error");}
        }
        if(rows.size()<BATCH)cursors.remove(status);
        else{
            var last=rows.getLast();
            cursors.put(status,new Cursor(last.time("startsAt"),last.id()));
        }
    }
}
