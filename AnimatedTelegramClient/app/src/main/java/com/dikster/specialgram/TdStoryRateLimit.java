package com.dikster.specialgram;

import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared flood-control gate for every story request queue in this process.
 * TDLib's retry_after applies to story traffic as a whole, not just one queue.
 */
public final class TdStoryRateLimit {
    private static final Pattern RETRY_AFTER =
            Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final long DEFAULT_BACKOFF_MS = 60_000L;
    private static final AtomicLong blockedUntil = new AtomicLong(0L);
    private static final AtomicLong nextRequestAt = new AtomicLong(0L);
    private static final long MIN_REQUEST_GAP_MS = 1_500L;

    private TdStoryRateLimit() { }

    public static void blockFor(long delayMs) {
        long delay = Math.max(1_000L, delayMs);
        long now = (System.nanoTime() / 1_000_000L);
        long deadline = delay > Long.MAX_VALUE - now ? Long.MAX_VALUE : now + delay;
        blockedUntil.accumulateAndGet(deadline, Math::max);
    }

    public static void blockFromError(String message) {
        long delay = DEFAULT_BACKOFF_MS;
        if (message != null) {
            Matcher matcher = RETRY_AFTER.matcher(message);
            if (matcher.find()) {
                try {
                    long seconds = Long.parseLong(matcher.group(1));
                    delay = seconds > Long.MAX_VALUE / 1_000L
                            ? Long.MAX_VALUE : seconds * 1_000L;
                } catch (NumberFormatException ignored) { }
            }
        }
        blockFor(delay);
    }

    public static long remainingDelayMs() {
        return Math.max(0L, blockedUntil.get() - (System.nanoTime() / 1_000_000L));
    }

    public static synchronized long reserveRequestSlot() {
        long now = (System.nanoTime() / 1_000_000L);
        long waitUntil = Math.max(blockedUntil.get(), nextRequestAt.get());
        if (waitUntil > now) return waitUntil - now;
        nextRequestAt.set(now + MIN_REQUEST_GAP_MS);
        return 0L;
    }
}
