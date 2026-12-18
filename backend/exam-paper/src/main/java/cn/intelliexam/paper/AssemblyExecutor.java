package cn.intelliexam.paper;

import cn.intelliexam.common.Problem;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.*;
import java.util.function.LongFunction;
import org.springframework.stereotype.Component;

/** 计算任务从 Web 线程转移，排队和执行共用预算。调用者在进入此处前释放 SQL 连接。 */
@Component
public class AssemblyExecutor {
    private static final int SIZE=Math.clamp(Runtime.getRuntime().availableProcessors()/3,1,4);
    private final ThreadPoolExecutor cpu=new ThreadPoolExecutor(SIZE,SIZE,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8),Thread.ofPlatform().name("paper-cpu-",1).factory(),new ThreadPoolExecutor.AbortPolicy());

    public <T>T call(LongFunction<T> work){
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
        Future<T> task;
        try{task=cpu.submit(()->work.apply(until));}
        catch(RejectedExecutionException ex){throw new Problem(429,"PAPER_BUSY","组卷排队已满，请稍后重试");}
        try{return task.get(4200,TimeUnit.MILLISECONDS);}
        catch(InterruptedException e){
            task.cancel(true);Thread.currentThread().interrupt();
            throw Problem.unavailable("组卷请求被中断");
        }catch(TimeoutException e){
            task.cancel(true);throw new Problem(422,"PAPER_SEARCH_TIMEOUT","未在时限内完成搜索，请重试");
        }catch(ExecutionException e){
            if(e.getCause() instanceof RuntimeException ex)throw ex;
            throw Problem.unavailable("组卷引擎异常");
        }
    }
    @PreDestroy public void close(){cpu.shutdownNow();}
}
