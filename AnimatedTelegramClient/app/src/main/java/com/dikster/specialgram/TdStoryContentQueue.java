package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rate-limited queue for fetching individual story payloads. */
public final class TdStoryContentQueue implements AutoCloseable {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }
    public interface Listener {
        void onStory(TdApi.Story story, boolean viewed);
        default void onError(TdApi.Error error) { }
        default void onUnavailable(long chatId, int storyId) { }
    }

    private static final long REQUEST_GAP_MS = 1_500L;
    private static final long MAX_BACKOFF_MS = 900_000L;
    private static final int MAX_RETRIES = 5;
    private static final int MAX_COMPLETED_STORIES = 4096;
    private static final Pattern RETRY_AFTER =
            Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)", Pattern.CASE_INSENSITIVE);

    private static final class Item {
        final long chatId;
        final int storyId;
        final boolean viewed;
        int retries;
        Item(long chatId, int storyId, boolean viewed) {
            this.chatId = chatId;
            this.storyId = storyId;
            this.viewed = viewed;
        }
        String key() { return chatId + ":" + storyId; }
    }

    private final Requester requester;
    private final Listener listener;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<Item> pending = new ArrayDeque<>();
    private final Set<String> queued = new HashSet<>();
    private final Set<String> completed = new LinkedHashSet<>();
    private boolean inFlight;
    private boolean closed;

    public TdStoryContentQueue(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void enqueue(long chatId, int storyId, boolean viewed) {
        boolean schedule;
        synchronized (this) {
            if (closed || chatId <= 0 || storyId <= 0) return;
            Item item = new Item(chatId, storyId, viewed);
            if (completed.contains(item.key()) || !queued.add(item.key())) return;
            pending.addLast(item);
            schedule = !inFlight;
            if (schedule) inFlight = true;
        }
        if (schedule) scheduleRequest(0L);
    }

    private void requestNext() {
        final Item item;
        synchronized (this) {
            if (closed) { inFlight = false; return; }
            long waitMs = TdStoryRateLimit.reserveRequestSlot();
            if (waitMs > 0L) {
                scheduleRequest(waitMs);
                return;
            }
            item = pending.pollFirst();
            if (item == null) { inFlight = false; return; }
        }
        try {
            requester.send(new TdApi.GetStory(item.chatId, item.storyId, false), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    synchronized (TdStoryContentQueue.this) {
                        if (closed) { inFlight = false; return; }
                        queued.remove(item.key());
                        if (result instanceof TdApi.Story) {
                            completed.add(item.key());
                            while (completed.size() > MAX_COMPLETED_STORIES) {
                                java.util.Iterator<String> iterator = completed.iterator();
                                if (!iterator.hasNext()) break;
                                iterator.next();
                                iterator.remove();
                            }
                        }
                    }
                    try {
                        if (result instanceof TdApi.Story) listener.onStory((TdApi.Story) result, item.viewed);
                        else listener.onError(new TdApi.Error(500,
                                "Telegram вернул некорректные данные истории"));
                    } catch (RuntimeException ignored) {
                    } finally {
                        finish(REQUEST_GAP_MS);
                    }
                }

                @Override public void onError(TdApi.Error error) {
                    long delay = REQUEST_GAP_MS;
                    boolean floodWait = error != null && (error.code == 429 || error.code == 420);
                    boolean transientFailure = error != null && (error.code == 408 || error.code >= 500);
                    boolean retryable = floodWait || transientFailure;
                    boolean unavailable = isUnavailableStory(error);
                    boolean exhausted = false;
                    synchronized (TdStoryContentQueue.this) {
                        if (closed) { inFlight = false; return; }
                        if (floodWait) {
                            // Flood waits are server-directed pacing, not a finite failure.
                            // Keep the story queued and retry only after the shared TDLib gate opens.
                            TdStoryRateLimit.blockFromError(error.message);
                            pending.addFirst(item);
                            delay = Math.max(retryDelay(error.message, item.retries),
                                    TdStoryRateLimit.remainingDelayMs());
                        } else if (transientFailure && ++item.retries <= MAX_RETRIES) {
                            pending.addFirst(item);
                            delay = retryDelay(error.message, item.retries);
                        } else {
                            queued.remove(item.key());
                            exhausted = transientFailure;
                        }
                    }
                    // Stories can disappear or become private while the queue is loading.
                    // This is a stale item, not an app-wide connection failure.
                    try {
                        if (unavailable) listener.onUnavailable(item.chatId, item.storyId);
                        else if (!retryable || exhausted)
                            listener.onError(error == null
                                    ? new TdApi.Error(500, "Не удалось загрузить историю") : error);
                    } catch (RuntimeException ignored) {
                    } finally {
                        finish(delay);
                    }
                }
            });
        } catch (RuntimeException failure) {
            synchronized (this) { queued.remove(item.key()); }
            try {
                listener.onError(new TdApi.Error(500, failure.getMessage() == null
                        ? "Не удалось отправить запрос истории" : failure.getMessage()));
            } catch (RuntimeException ignored) {
            } finally {
                finish(REQUEST_GAP_MS);
            }
        }
    }

    private void scheduleRequest(long delayMs) {
        try {
            scheduler.schedule(this::requestNext, delayMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            synchronized (this) {
                inFlight = false;
                for (Item item : pending) queued.remove(item.key());
                pending.clear();
            }
        }
    }

    private boolean isUnavailableStory(TdApi.Error error) {
        if (error == null || error.code != 400 && error.code != 404) return false;
        String message = error.message == null ? "" : error.message.toLowerCase(java.util.Locale.ROOT);
        return error.code == 404
                || message.contains("chat not found")
                || message.contains("cant access the chat")
                || message.contains("can't access the chat")
                || message.contains("story not found")
                || message.contains("story is not found")
                || message.contains("can't access the story")
                || message.contains("cant access the story");
    }

    private long retryDelay(String message, int attempt) {
        if (message != null) {
            Matcher matcher = RETRY_AFTER.matcher(message);
            if (matcher.find()) {
                try {
                    long seconds = Long.parseLong(matcher.group(1));
                    // A server-provided retry_after is authoritative; never retry earlier
                    // merely because it exceeds the local exponential-backoff ceiling. The
                    // shared rate-limit gate also coordinates other story request queues.
                    long serverDelay = seconds > Long.MAX_VALUE / 1_000L
                            ? Long.MAX_VALUE : seconds * 1_000L;
                    return Math.max(1_000L, serverDelay);
                } catch (NumberFormatException ignored) { }
            }
        }
        return Math.min(MAX_BACKOFF_MS, 1_000L << Math.min(attempt, 5));
    }

    private void finish(long delayMs) {
        synchronized (this) {
            if (closed) { inFlight = false; return; }
            if (pending.isEmpty()) { inFlight = false; return; }
        }
        scheduleRequest(delayMs);
    }

    @Override public synchronized void close() {
        closed = true;
        pending.clear();
        queued.clear();
        completed.clear();
        inFlight = false;
        scheduler.shutdownNow();
    }
}
