package cn.intelliexam.examination;

import cn.intelliexam.common.Problem;
import cn.intelliexam.examination.StudentSheet.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongFunction;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import static org.junit.jupiter.api.Assertions.*;
import static cn.intelliexam.examination.PaperCacheSettings.Mode.*;

class PaperCacheTest {
    private final SimpleMeterRegistry metrics=new SimpleMeterRegistry();
    private final TestRedis redis=new TestRedis();
    private final AtomicInteger reads=new AtomicInteger();
    private final LongFunction<Sheet> source=id->{
        reads.incrementAndGet();
        return new Sheet(Long.toString(id),List.of(new Item("21","3","单选","SINGLE",
            "选择甲",BigDecimal.TEN,List.of("甲","乙"),List.of("72"))));
    };

    static class TestRedis extends PaperRedis {
        private final ConcurrentMap<Long,String> values=new ConcurrentHashMap<>();
        private final ConcurrentMap<Long,String> leases=new ConcurrentHashMap<>();
        private final CountDownLatch collision=new CountDownLatch(1);
        private volatile boolean down;

        TestRedis(){super(null);}
        @Override String get(long id,long remaining){
            if(down)throw new DataAccessResourceFailureException("redis");
            return values.get(id);
        }
        @Override void put(long id,String value,long remaining){values.put(id,value);}
        @Override synchronized boolean acquire(long id,String token,int max){
            boolean acquired=leases.size()<max&&leases.putIfAbsent(id,token)==null;
            if(!acquired)collision.countDown();
            return acquired;
        }
        @Override void release(String token){leases.values().remove(token);}
        @Override void invalidate(long id){values.remove(id);}
    }

    private PaperCache cache(PaperCacheSettings.Mode mode,long timeout){
        return new PaperCache(new PaperCacheSettings(mode,8192,Duration.ofSeconds(90),1,
            Duration.ofMillis(timeout),true),redis,metrics);
    }

    @Test void modesAndVersionIsolation(){
        var off=cache(OFF,1000);
        off.read(1,100,false,source);
        off.read(1,100,false,source);
        assertTrue(redis.values.isEmpty());
        assertEquals(2,reads.get());
        var l2=cache(REDIS,1000);
        var first=l2.read(1,100,false,source);
        assertEquals(first,l2.read(1,100,false,source));
        redis.invalidate(1);
        l2.read(1,100,false,source);
        assertEquals(4,reads.get());
        var both=cache(TWO_LEVEL,1000);
        assertEquals(first,both.read(1,100,false,source));
        redis.invalidate(1);
        assertEquals(first,both.read(1,100,false,source));
        assertEquals(4,reads.get());
        assertEquals("2",both.read(2,100,false,source).versionId());
        both.evict(1);
        both.read(1,100,false,source);
        assertEquals(6,reads.get());
        assertThrows(UnsupportedOperationException.class,()->first.items().clear());
        assertThrows(UnsupportedOperationException.class,()->first.items().getFirst().options().clear());
        assertEquals("ie:v2:paper:123:student:1",PaperRedis.key(123));
        assertTrue(PaperRedis.ttl(7200)>7200);
        assertTrue(PaperRedis.ttl(-3600)>0);
        for(var meter:metrics.getMeters())
            assertTrue(meter.getId().getTags().stream().allMatch(tag->List.of("tier","result").contains(tag.getKey())));
    }

    @Test void malformedUnexpectedAndWrongVersionReloadFromMysql(){
        var cache=cache(REDIS,1000);
        var expected=cache.read(1,100,false,source);
        var good=redis.values.get(1L);
        for(String bad:List.of("broken",good.replace("\"versionId\":\"1\"","\"versionId\":\"2\""),
            good.replace("\"stem\":","\"correct\":true,\"stem\":"),good+"{}")){
            redis.values.put(1L,bad);
            assertEquals(expected,cache.read(1,100,false,source));
            assertEquals(good,redis.values.get(1L));
        }
        assertEquals(5,reads.get());
    }

    @Test void missingAndInvalidIdsNeverTurnIntoPositiveHits(){
        var cache=cache(TWO_LEVEL,1000);
        LongFunction<Sheet> absent=id->{reads.incrementAndGet();throw Problem.missing();};
        assertEquals(400,assertThrows(Problem.class,()->cache.read(0,100,false,absent)).status());
        for(int i=0;i<2;i++)
            assertEquals(404,assertThrows(Problem.class,()->cache.read(1,100,false,absent)).status());
        assertEquals(1,reads.get());
        assertTrue(redis.values.isEmpty());
        cache.evict(1);
        assertEquals("1",cache.read(1,100,false,source).versionId());
    }

    @Test void redisOutageAndRecoveryDoNotHideDatabaseFailure(){
        var cache=cache(TWO_LEVEL,1000);
        redis.down=true;
        var original=cache.read(1,100,false,source);
        assertSame(original,cache.read(1,100,false,source));
        assertTrue(redis.values.isEmpty());
        redis.down=false;
        cache.read(1,100,true,source);
        assertTrue(redis.values.containsKey(1L));
        assertThrows(DataAccessResourceFailureException.class,()->cache.read(2,100,false,id->{
            reads.incrementAndGet();
            throw new DataAccessResourceFailureException("mysql");
        }));
        assertEquals(3,reads.get());
        assertTrue(redis.leases.isEmpty());
    }

    @Test void boundedWaitNeverStartsSecondOrigin(){
        var cache=cache(TWO_LEVEL,25);
        redis.leases.put(1L,"1:other");
        assertEquals(503,assertThrows(Problem.class,()->cache.read(2,100,false,source)).status());
        assertEquals(0,reads.get());
        assertEquals("1:other",redis.leases.get(1L));
    }

    @Test void outageLimitsDifferentVersionsAndFollowerTimeoutLeavesLeaderRunning() throws Exception{
        redis.down=true;
        var cache=cache(TWO_LEVEL,30);
        var started=new CountDownLatch(1);
        var finish=new CountDownLatch(1);
        try(var pool=Executors.newSingleThreadExecutor()){
            var leader=pool.submit(()->cache.read(1,100,false,id->{
                started.countDown();
                try{assertTrue(finish.await(10,TimeUnit.SECONDS));}
                catch(InterruptedException ex){throw new AssertionError(ex);}
                return source.apply(id);
            }));
            try{
                assertTrue(started.await(5,TimeUnit.SECONDS));
                for(long version:List.of(1L,2L))
                    assertEquals(503,assertThrows(Problem.class,()->cache.read(version,100,false,source)).status());
                assertEquals(0,reads.get());
            }finally{
                finish.countDown();
            }
            assertSame(leader.get(),cache.read(1,100,false,source));
            assertEquals("2",cache.read(2,100,false,source).versionId());
            assertEquals(2,reads.get());
        }
    }

    @Test void concurrentRequestsAndAnotherInstanceShareOneLoad() throws Exception{
        var cache=cache(TWO_LEVEL,5000);
        var other=cache(TWO_LEVEL,5000);
        var started=new CountDownLatch(1);
        var finish=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(3)){
            var leader=pool.submit(()->cache.read(1,100,false,id->{
                started.countDown();
                try{assertTrue(finish.await(6,TimeUnit.SECONDS));}
                catch(InterruptedException ex){throw new AssertionError(ex);}
                return source.apply(id);
            }));
            assertTrue(started.await(5,TimeUnit.SECONDS));
            var follower=pool.submit(()->cache.read(1,100,false,source));
            var remote=pool.submit(()->other.read(1,100,false,source));
            assertTrue(redis.collision.await(5,TimeUnit.SECONDS));
            finish.countDown();
            assertSame(leader.get(),follower.get());
            assertEquals(leader.get(),remote.get());
            assertEquals(1,reads.get());
        }
    }
}
