package cn.intelliexam.ai.gateway;

import java.util.concurrent.TimeUnit;

/** 单实例、按供应商隔离。半开期间只允许一个探测请求。 */
final class Circuit {
    private int failures;
    private long retryAt;
    private boolean probing;

    synchronized String state(long now) {
        if (failures < 3) return "CLOSED";
        return now < retryAt ? "OPEN" : "HALF_OPEN";
    }

    synchronized boolean acquire(long now) {
        if (failures < 3) return true;
        if (probing || now < retryAt) return false;
        probing = true;
        return true;
    }

    synchronized void complete(long now, boolean failed) {
        probing = false;
        if (!failed) failures = 0;
        else if (++failures >= 3) retryAt = now + TimeUnit.SECONDS.toNanos(30);
    }

    synchronized void release() { probing = false; }
}
