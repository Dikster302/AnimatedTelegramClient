package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Loads complete TDLib chat lists using the update-driven LoadChats API. */
public final class TdChatListLoader implements AutoCloseable {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface CompletionListener { void onAllChatListsLoaded(); }
    public interface FailureListener { void onLoadFailed(String listName, TdApi.Error error); }
    public interface Requester {
        void request(TdApi.Function<?> function, Callback callback);
    }

    private static final int PAGE_SIZE = 100;
    private static final long REQUEST_INTERVAL_MS = 50L;
    private static final long DEFAULT_BACKOFF_MS = 60_000L;
    private static final long MAX_BACKOFF_MS = 900_000L;
    private static final Pattern RETRY_AFTER =
            Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)", Pattern.CASE_INSENSITIVE);

    private static final class Task {
        final TdApi.ChatList list;
        final String key;
        Task(TdApi.ChatList list, String key) {
            this.list = list;
            this.key = key;
        }
    }

    private final Requester requester;
    private final CompletionListener completionListener;
    private final FailureListener failureListener;
    private final java.util.Set<String> completedLists = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean completionNotified = new AtomicBoolean(false);
    private final ConcurrentLinkedQueue<Task> tasks = new ConcurrentLinkedQueue<>();
    private final java.util.Set<String> loadingLists = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, Integer> transientRetries = new ConcurrentHashMap<>();
    private final AtomicBoolean scheduled = new AtomicBoolean(false);
    private final AtomicBoolean inFlight = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "specialgram-chat-loader");
        thread.setDaemon(true);
        return thread;
    });

    public TdChatListLoader(Requester requester) { this(requester, null, null); }

    public TdChatListLoader(Requester requester, CompletionListener completionListener) {
        this(requester, completionListener, null);
    }

    public TdChatListLoader(Requester requester, CompletionListener completionListener,
                            FailureListener failureListener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
        this.completionListener = completionListener;
        this.failureListener = failureListener;
    }

    private void markListCompleted(String key) {
        completedLists.add(key);
        loadingLists.remove(key);
        transientRetries.remove(key);
        if (completedLists.contains("main") && completedLists.contains("archive")
                && completionNotified.compareAndSet(false, true)
                && completionListener != null) {
            try { completionListener.onAllChatListsLoaded(); }
            catch (RuntimeException ignored) { }
        }
    }

    public void load(TdApi.ChatList list, boolean archived) {
        if (closed.get() || list == null) return;
        String key = archived ? "archive" : "main";
        if (completedLists.contains(key) || !loadingLists.add(key)) return;
        tasks.offer(new Task(list, key));
        schedule(0L);
    }

    public void loadFolder(int folderId) {
        if (closed.get() || folderId <= 0) return;
        String key = "folder:" + folderId;
        if (completedLists.contains(key) || !loadingLists.add(key)) return;
        tasks.offer(new Task(new TdApi.ChatListFolder(folderId), key));
        schedule(0L);
    }

    private void schedule(long delayMs) {
        if (closed.get() || !scheduled.compareAndSet(false, true)) return;
        try {
            executor.schedule(() -> {
                scheduled.set(false);
                if (!closed.get()) dispatch();
            }, Math.max(0L, delayMs), TimeUnit.MILLISECONDS);
        } catch (RuntimeException ignored) {
            scheduled.set(false);
        }
    }

    private void dispatch() {
        if (closed.get() || !inFlight.compareAndSet(false, true)) return;
        Task task = tasks.poll();
        if (task == null) {
            inFlight.set(false);
            return;
        }
        try {
            requester.request(new TdApi.LoadChats(task.list, PAGE_SIZE), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    if (closed.get()) return;
                    if (result instanceof TdApi.Ok) {
                        transientRetries.remove(task.key);
                        // TDLib emits updateNewChat/updateChatPosition for each loaded page.
                        // Keep loading until TDLib explicitly reports that the list is exhausted.
                        tasks.offer(task);
                    } else {
                        long retryDelay = retryTask(task, new TdApi.Error(500,
                                "Unexpected response while loading " + task.key));
                        finish(retryDelay);
                        return;
                    }
                    finish(REQUEST_INTERVAL_MS);
                }

                @Override public void onError(TdApi.Error error) {
                    if (closed.get()) return;
                    if (error != null && (error.code == 429 || error.code == 420)) {
                        tasks.offer(task);
                        finish(parseBackoff(error.message));
                    } else if (error != null && error.code == 404) {
                        // 404 is TDLib's normal end-of-list signal for LoadChats.
                        markListCompleted(task.key);
                        finish(REQUEST_INTERVAL_MS);
                    } else {
                        // A temporary TDLib/network failure must not permanently stop chat
                        // loading after the first five retries. Keep the list queued and use
                        // capped exponential backoff until TDLib confirms end-of-list (404)
                        // or a later request succeeds.
                        finish(retryTask(task, error));
                    }
                }
            });
        } catch (RuntimeException failure) {
            if (closed.get()) return;
            // A thrown transport/request error is treated like a transient TDLib error;
            // otherwise one local exception could leave the user's chat list half-loaded.
            finish(retryTask(task, new TdApi.Error(500, failure.getMessage() == null
                    ? "Chat list request failed" : failure.getMessage())));
        }
    }

    private long retryTask(Task task, TdApi.Error error) {
        int attempt = transientRetries.merge(task.key, 1, Integer::sum);
        tasks.offer(task);
        // Surface a persistent failure without abandoning the queue. Report at the
        // threshold and then sparsely so the UI is not flooded during a long outage.
        if (attempt == 6 || attempt % 10 == 0) reportFailure(task.key, error);
        int shift = Math.min(attempt, 11);
        return Math.min(MAX_BACKOFF_MS, 750L << shift);
    }

    private void reportFailure(String key, TdApi.Error error) {
        if (failureListener == null) return;
        try { failureListener.onLoadFailed(key, error); }
        catch (RuntimeException ignored) { }
    }

    private void finish(long delayMs) {
        inFlight.set(false);
        schedule(delayMs);
    }

    private static long parseBackoff(String message) {
        if (message == null) return DEFAULT_BACKOFF_MS;
        Matcher matcher = RETRY_AFTER.matcher(message);
        if (!matcher.find()) return DEFAULT_BACKOFF_MS;
        try {
            long seconds = Long.parseLong(matcher.group(1));
            // Telegram's explicit flood wait takes precedence over our local retry
            // ceiling. Saturate on overflow instead of accidentally retrying early.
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
        tasks.clear();
        loadingLists.clear();
        transientRetries.clear();
        completedLists.clear();
    }
}
