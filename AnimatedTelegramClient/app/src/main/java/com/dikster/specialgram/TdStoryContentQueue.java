package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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
        default void onStoryMetadata(TdApi.Story story) { }
        default void onError(TdApi.Error error) { }
        default void onUnavailable(long chatId, int storyId) { }
    }

    private static final long REQUEST_GAP_MS = 1_500L;
    private static final long MAX_BACKOFF_MS = 900_000L;
    private static final int MAX_RETRIES = 5;
    private static final int MAX_COMPLETED_STORIES = 4096;

    private static final class Item {
        final long chatId;
        final int storyId;
        final boolean viewed;
        boolean metadataOnly;
        int retries;
        Item(long chatId, int storyId, boolean viewed) {
            this(chatId, storyId, viewed, false);
        }
        Item(long chatId, int storyId, boolean viewed, boolean metadataOnly) {
            this.chatId = chatId;
            this.storyId = storyId;
            this.viewed = viewed;
            this.metadataOnly = metadataOnly;
        }
        String key() { return chatId + ":" + storyId; }
    }

    private final Requester requester;
    private final Listener listener;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<Item> pending = new ArrayDeque<>();
    private final Set<String> queued = new HashSet<>();
    private final Set<String> completed = new LinkedHashSet<>();
    private final Set<String> refreshAfterCurrent = new HashSet<>();
    private String activeKey;
    private boolean inFlight;
    private boolean closed;

    public TdStoryContentQueue(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void enqueue(long chatId, int storyId, boolean viewed) {
        enqueueInternal(chatId, storyId, viewed, false);
    }

    /** Re-fetches metadata even if this story was loaded earlier. */
    public void enqueueRefresh(long chatId, int storyId) {
        enqueueInternal(chatId, storyId, false, true);
    }

    private void enqueueInternal(long chatId, int storyId, boolean viewed, boolean refresh) {
        boolean schedule;
        synchronized (this) {
            if (closed || chatId <= 0 || storyId <= 0) return;
            Item item = new Item(chatId, storyId, viewed, refresh);
            if (refresh) completed.remove(item.key());
            if (completed.contains(item.key())) return;
            if (!queued.add(item.key())) {
                if (refresh) {
                    if (item.key().equals(activeKey)) {
                        // An active response may predate a mutation. Follow it with
                        // one metadata-only read after the active request completes.
                        refreshAfterCurrent.add(item.key());
                    } else {
                        // The request is queued but has not started yet. Promote that
                        // queued item instead of silently losing the forced refresh.
                        for (Item pendingItem : pending) {
                            if (pendingItem.key().equals(item.key())) {
                                pendingItem.metadataOnly = true;
                                break;
                            }
                        }
                    }
                }
                return;
            }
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
            activeKey = item.key();
        }
        try {
            requester.send(new TdApi.GetStory(item.chatId, item.storyId, false), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    synchronized (TdStoryContentQueue.this) {
                        if (closed) { inFlight = false; return; }
                        activeKey = null;
                        queued.remove(item.key());
                        boolean refreshAgain = refreshAfterCurrent.remove(item.key());
                        // A forced refresh means this response may predate a story mutation.
                        // Never let its captured viewed flag overwrite the current UI state.
                        if (refreshAgain) item.metadataOnly = true;
                        if (result instanceof TdApi.Story) {
                            completed.add(item.key());
                            while (completed.size() > MAX_COMPLETED_STORIES) {
                                java.util.Iterator<String> iterator = completed.iterator();
                                if (!iterator.hasNext()) break;
                                iterator.next();
                                iterator.remove();
                            }
                        }
                        // Preserve the forced read even if TDLib returned an unexpected
                        // object; the next read is metadata-only and cannot change viewed state.
                        if (refreshAgain && queued.add(item.key()))
                            pending.addLast(new Item(item.chatId, item.storyId, false, true));
                    }
                    try {
                        if (result instanceof TdApi.Story) {
                            if (item.metadataOnly) listener.onStoryMetadata((TdApi.Story) result);
                            else listener.onStory((TdApi.Story) result, item.viewed);
                        } else listener.onError(new TdApi.Error(500,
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
                        activeKey = null;
                        // A forced metadata refresh requested during this in-flight
                        // read must remain metadata-only if the read has to be retried.
                        // Otherwise a late retry could overwrite the user's newer viewed
                        // state using the stale flag captured by the original queue item.
                        boolean refreshAgain = refreshAfterCurrent.remove(item.key());
                        if (refreshAgain) item.metadataOnly = true;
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
            synchronized (this) {
                activeKey = null;
                boolean refreshAgain = refreshAfterCurrent.remove(item.key());
                if (refreshAgain && !closed) {
                    // This request has no callback to deliver the follow-up. Keep the
                    // existing queued key and retry this same item as metadata-only.
                    item.metadataOnly = true;
                    pending.addFirst(item);
                } else {
                    queued.remove(item.key());
                }
            }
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
        long exponentialFallback = Math.min(MAX_BACKOFF_MS,
                1_000L << Math.min(attempt, 5));
        // A server-provided retry_after is authoritative and may exceed the
        // local exponential-backoff ceiling.
        return Math.max(1_000L,
                NativeCore.storyRetryAfterMs(message, exponentialFallback));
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
        refreshAfterCurrent.clear();
        activeKey = null;
        inFlight = false;
        scheduler.shutdownNow();
    }
}
