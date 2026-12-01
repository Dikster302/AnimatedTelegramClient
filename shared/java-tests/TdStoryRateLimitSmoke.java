package com.dikster.specialgram;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Regression tests for monotonic deadlines and process-wide story request pacing. */
public final class TdStoryRateLimitSmoke {
    private TdStoryRateLimitSmoke() { }

    public static void main(String[] args) throws Exception {
        check(TdStoryRateLimit.deadlineAfter(-100L, 10L) == -90L,
                "negative monotonic origin");
        check(TdStoryRateLimit.deadlineAfter(-100L, Long.MAX_VALUE)
                        == Long.MAX_VALUE - 100L,
                "large delay from negative origin");
        check(TdStoryRateLimit.deadlineAfter(Long.MAX_VALUE - 5L, 10L)
                        == Long.MAX_VALUE,
                "positive overflow saturates");
        check(TdStoryRateLimit.deadlineAfter(7L, 0L) == 7L,
                "zero delay");

        final int workers = 24;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger immediateReservations = new AtomicInteger();
        AtomicInteger delayedReservations = new AtomicInteger();
        Thread[] threads = new Thread[workers];
        for (int i = 0; i < workers; i++) {
            threads[i] = new Thread(() -> {
                ready.countDown();
                try {
                    if (!start.await(3, TimeUnit.SECONDS))
                        throw new AssertionError("reservation start timed out");
                    long wait = TdStoryRateLimit.reserveRequestSlot();
                    if (wait == 0L) immediateReservations.incrementAndGet();
                    else {
                        check(wait > 0L && wait <= 1_500L,
                                "reserved slot wait is within the pacing window");
                        delayedReservations.incrementAndGet();
                    }
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(error);
                }
            });
            threads[i].start();
        }
        check(ready.await(3, TimeUnit.SECONDS), "workers ready");
        start.countDown();
        for (Thread thread : threads) thread.join(3_000L);
        for (Thread thread : threads) check(!thread.isAlive(), "worker completed");

        check(immediateReservations.get() == 1,
                "exactly one concurrent caller reserves the immediate slot");
        check(delayedReservations.get() == workers - 1,
                "all other concurrent callers are paced");

        System.out.println("Specialgram story rate-limit smoke tests passed");
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError("Failed: " + name);
    }
}
