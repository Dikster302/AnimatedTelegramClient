package com.dikster.specialgram;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Shared flood-control gate for every story request queue in this process.
 * TDLib's retry_after applies to story traffic as a whole, not just one queue.
 */
public final class TdStoryRateLimit {
    private static final long DEFAULT_BACKOFF_MS = 60_000L;
    private static final AtomicLong blockedUntil = new AtomicLong(Long.MIN_VALUE);
    private static final AtomicLong nextRequestAt = new AtomicLong(Long.MIN_VALUE);
    private static final long MIN_REQUEST_GAP_MS = 1_500L;

    private TdStoryRateLimit() { }

    public static void blockFor(long delayMs) {
        long delay = Math.max(1_000L, delayMs);
        long now = (System.nanoTime() / 1_000_000L);
        long deadline = deadlineAfter(now, delay);
        blockedUntil.accumulateAndGet(deadline, Math::max);
    }

    public static void blockFromError(String message) {
        long delay = NativeCore.storyRetryAfterMs(message, DEFAULT_BACKOFF_MS);
        blockFor(delay);
    }

    /** Saturating addition that remains correct even if nanoTime has a negative origin. */
    public static long deadlineAfter(long monotonicMillis, long delayMs) {
        if (delayMs <= 0L) return monotonicMillis;
        if (monotonicMillis > 0L && delayMs > Long.MAX_VALUE - monotonicMillis)
            return Long.MAX_VALUE;
        return monotonicMillis + delayMs;
    }

    public static long remainingDelayMs() {
        long now = System.nanoTime() / 1_000_000L;
        long deadline = blockedUntil.get();
        return remainingUntil(deadline, now);
    }

    private static long remainingUntil(long deadline, long now) {
        if (deadline <= now) return 0L;
        // A monotonic clock may have a negative origin; saturate a very large
        // positive distance instead of overflowing subtraction.
        if (now < 0L && deadline > Long.MAX_VALUE + now) return Long.MAX_VALUE;
        return deadline - now;
    }

    public static synchronized long reserveRequestSlot() {
        long now = (System.nanoTime() / 1_000_000L);
        long waitUntil = Math.max(blockedUntil.get(), nextRequestAt.get());
        long waitMs = remainingUntil(waitUntil, now);
        if (waitMs > 0L) return waitMs;
        nextRequestAt.set(deadlineAfter(now, MIN_REQUEST_GAP_MS));
        return 0L;
    }
}
