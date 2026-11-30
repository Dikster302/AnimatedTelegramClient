package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Serializes story lookups and respects TDLib flood-control responses. */
public final class ChatStoryRequestQueue implements AutoCloseable {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void request(long chatId, Callback callback);
    }
    public interface ResultListener {
        void onResult(TdApi.Object result);
    }

    private static final Pattern RETRY_AFTER =
            Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)", Pattern.CASE_INSENSITIVE);
    // Story lookups are deliberately paced to avoid flooding Telegram while a large chat list loads.
    private static final long NORMAL_DELAY_MS = 8_000L;
    private static final long CHAT_REFRESH_COOLDOWN_MS = 10 * 60_000L;
    private static final long DEFAULT_BACKOFF_MS = 60_000L;
    private static final long MAX_BACKOFF_MS = 900_000L;

    private final Requester requester;
    private final ResultListener resultListener;
    private final ConcurrentLinkedQueue<Long> queue = new ConcurrentLinkedQueue<>();
    private final java.util.Set<Long> pending = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<Long, Long> lastRequestedAt = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Integer> transientRetries = new ConcurrentHashMap<>();
    private final AtomicBoolean scheduled = new AtomicBoolean(false);
    private final AtomicBoolean inFlight = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicLong backoffUntil = new AtomicLong(0L);
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "specialgram-story-queue");
        thread.setDaemon(true);
        return thread;
    });

    public ChatStoryRequestQueue(Requester requester, ResultListener resultListener) {
        this.requester = requester;
        this.resultListener = resultListener;
    }

    public void enqueue(long chatId) {
        if (closed.get() || chatId == 0L) return;
        long now = (System.nanoTime() / 1_000_000L);
        Long last = lastRequestedAt.get(chatId);
        if (last != null && now - last < CHAT_REFRESH_COOLDOWN_MS) return;
        if (pending.add(chatId)) {
            queue.offer(chatId);
            schedule(0L);
        }
    }

    private void schedule(long delayMs) {
        if (closed.get() || !scheduled.compareAndSet(false, true)) return;
        try {
            executor.schedule(() -> {
                scheduled.set(false);
                if (!closed.get()) dispatchNext();
            }, Math.max(0L, delayMs), TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            scheduled.set(false);
        }
    }

    private void dispatchNext() {
        if (closed.get() || !inFlight.compareAndSet(false, true)) return;
        Long chatId = queue.poll();
        if (chatId == null) {
            inFlight.set(false);
            return;
        }
        long waitMs = Math.max(Math.max(0L, backoffUntil.get() - (System.nanoTime() / 1_000_000L)),
                TdStoryRateLimit.remainingDelayMs());
        if (waitMs == 0L) waitMs = TdStoryRateLimit.reserveRequestSlot();
        if (waitMs > 0L) {
            queue.offer(chatId);
            inFlight.set(false);
            schedule(waitMs);
            return;
        }
        try {
            lastRequestedAt.put(chatId, (System.nanoTime() / 1_000_000L));
            requester.request(chatId, new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    if (closed.get()) return;
                    pending.remove(chatId);
                    transientRetries.remove(chatId);
                    try { resultListener.onResult(result); }
                    catch (RuntimeException ignored) { }
                    finally { finish(NORMAL_DELAY_MS); }
                }
                @Override public void onError(TdApi.Error error) {
                    if (closed.get()) return;
                    if (error != null && (error.code == 429 || error.code == 420)) {
                        long delay = parseBackoff(error.message);
                        long now = (System.nanoTime() / 1_000_000L);
                        long deadline = delay > Long.MAX_VALUE - now ? Long.MAX_VALUE : now + delay;
                        backoffUntil.accumulateAndGet(deadline, Math::max);
                        TdStoryRateLimit.blockFor(delay);
                        queue.offer(chatId);
                        finish(Math.max(delay, TdStoryRateLimit.remainingDelayMs()));
                    } else if (error != null && (error.code == 408 || error.code >= 500)) {
                        int attempt = transientRetries.merge(chatId, 1, Integer::sum);
                        if (attempt <= 5) {
                            queue.offer(chatId);
                            long retryDelay = Math.min(MAX_BACKOFF_MS,
                                    1_000L << Math.min(attempt, 10));
                            finish(retryDelay);
                        } else {
                            transientRetries.remove(chatId);
                            pending.remove(chatId);
                            finish(NORMAL_DELAY_MS);
                        }
                    } else {
                        // Access-denied / unavailable chats should not be retried on every
                        // subsequent chat-list update. Keep the cooldown timestamp so the
                        // same inaccessible peer is checked at most once per cooldown window.
                        transientRetries.remove(chatId);
                        pending.remove(chatId);
                        finish(NORMAL_DELAY_MS);
                    }
                }
            });
        } catch (RuntimeException failure) {
            pending.remove(chatId);
            lastRequestedAt.remove(chatId);
            transientRetries.remove(chatId);
            finish(NORMAL_DELAY_MS);
        }
    }

    private void finish(long delayMs) {
        inFlight.set(false);
        if (!closed.get()) schedule(delayMs);
    }

    private static long parseBackoff(String message) {
        if (message == null) return DEFAULT_BACKOFF_MS;
        Matcher matcher = RETRY_AFTER.matcher(message);
        if (!matcher.find()) return DEFAULT_BACKOFF_MS;
        try {
            long seconds = Long.parseLong(matcher.group(1));
            // Respect Telegram's explicit flood wait even when it exceeds our
            // locally chosen exponential-backoff ceiling.
            long serverDelay = seconds > Long.MAX_VALUE / 1_000L
                    ? Long.MAX_VALUE : seconds * 1_000L;
            return Math.max(1_000L, serverDelay);
        } catch (NumberFormatException ignored) {
            return DEFAULT_BACKOFF_MS;
        }
    }

    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        executor.shutdownNow();
        queue.clear();
        pending.clear();
        lastRequestedAt.clear();
        transientRetries.clear();
    }
}
