package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Serializes media downloads and backs off on TDLib 429 responses. */
public final class TdFileDownloadQueue {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }
    public interface Listener {
        default void onFailed(int fileId, String reason) { }
    }

    private static final long REQUEST_GAP_MS = 180L;
    private static final long MAX_BACKOFF_MS = 900_000L;
    private static final int MAX_RETRIES = 6;
    private static final int MAX_COMPLETED_FILES = 4096;
    private static final Pattern RETRY_AFTER =
            Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)", Pattern.CASE_INSENSITIVE);

    private final Requester requester;
    private final Listener listener;
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<Integer> pending = new ArrayDeque<>();
    private final Set<Integer> requested = new HashSet<>();
    private final Set<Integer> completed = new LinkedHashSet<>();
    private final Map<Integer, Integer> retries = new HashMap<>();
    private boolean inFlight;
    private boolean closed;

    public TdFileDownloadQueue(Requester requester) {
        this(requester, null);
    }

    public TdFileDownloadQueue(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
        this.listener = listener == null ? new Listener() { } : listener;
    }

    private void notifyFailed(int fileId, String reason) {
        try { listener.onFailed(fileId, reason == null ? "Не удалось загрузить файл" : reason); }
        catch (RuntimeException ignored) { }
    }

    public void enqueue(int fileId) {
        boolean schedule;
        synchronized (this) {
            if (closed || fileId <= 0 || completed.contains(fileId) || !requested.add(fileId)) return;
            pending.addLast(fileId);
            schedule = !inFlight;
            if (schedule) inFlight = true;
        }
        if (schedule) scheduleRequest(0L);
    }

    public synchronized void markCompleted(int fileId) {
        requested.remove(fileId);
        completed.add(fileId);
        while (completed.size() > MAX_COMPLETED_FILES) {
            java.util.Iterator<Integer> iterator = completed.iterator();
            if (!iterator.hasNext()) break;
            iterator.next();
            iterator.remove();
        }
        retries.remove(fileId);
        pending.removeIf(id -> id == fileId);
    }

    private void requestNext() {
        final Integer fileId;
        synchronized (this) {
            if (closed) { inFlight = false; return; }
            fileId = pending.pollFirst();
            if (fileId == null) { inFlight = false; return; }
        }
        try {
            requester.send(new TdApi.DownloadFile(fileId, 32, 0, 0, false), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    synchronized (TdFileDownloadQueue.this) {
                        if (closed) { inFlight = false; return; }
                    }
                    long delay = REQUEST_GAP_MS;
                    boolean failed = false;
                    String failureReason = "Telegram не вернул файл для загрузки";
                    if (result instanceof TdApi.File) {
                        TdApi.File file = (TdApi.File) result;
                        if (file.local != null && file.local.isDownloadingCompleted
                                && file.local.path != null && !file.local.path.trim().isEmpty()
                                && new java.io.File(file.local.path).isFile()) {
                            markCompleted(fileId);
                        } else if (file.local == null || file.local.isDownloadingCompleted) {
                            synchronized (TdFileDownloadQueue.this) {
                                int attempt = retries.getOrDefault(fileId, 0) + 1;
                                if (attempt <= MAX_RETRIES) {
                                    retries.put(fileId, attempt);
                                    pending.addFirst(fileId);
                                    delay = Math.min(30_000L, 500L << attempt);
                                } else {
                                    requested.remove(fileId);
                                    retries.remove(fileId);
                                    failed = true;
                                    failureReason = "Не удалось получить локальный файл после повторных попыток";
                                }
                            }
                        }
                    } else {
                        synchronized (TdFileDownloadQueue.this) {
                            requested.remove(fileId);
                            retries.remove(fileId);
                        }
                        failed = true;
                    }
                    if (failed) notifyFailed(fileId, failureReason);
                    finishAndContinue(delay);
                }

                @Override public void onError(TdApi.Error error) {
                    long delay = REQUEST_GAP_MS;
                    boolean failed = false;
                    String failureReason = error == null || error.message == null
                            ? "Не удалось загрузить файл" : error.message;
                    synchronized (TdFileDownloadQueue.this) {
                        if (closed) { inFlight = false; return; }
                        boolean retryable = error != null && (error.code == 429 || error.code == 420
                                || error.code == 408 || error.code >= 500);
                        if (retryable) {
                            int attempt = retries.getOrDefault(fileId, 0) + 1;
                            if (attempt <= MAX_RETRIES) {
                                retries.put(fileId, attempt);
                                pending.addFirst(fileId);
                                delay = retryDelay(error.message, attempt);
                            } else {
                                requested.remove(fileId);
                                retries.remove(fileId);
                                failed = true;
                            }
                        } else {
                            requested.remove(fileId);
                            retries.remove(fileId);
                            failed = true;
                        }
                    }
                    if (failed) notifyFailed(fileId, failureReason);
                    finishAndContinue(delay);
                }
            });
        } catch (RuntimeException failure) {
            synchronized (this) {
                if (closed) { inFlight = false; return; }
                requested.remove(fileId);
                retries.remove(fileId);
            }
            notifyFailed(fileId, failure.getMessage());
            finishAndContinue(REQUEST_GAP_MS);
        }
    }

    /** Schedules the next download without leaving the queue permanently locked
     * when close() races with enqueue/callback delivery or the executor rejects work. */
    private void scheduleRequest(long delayMs) {
        try {
            scheduler.schedule(this::requestNext, delayMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            synchronized (this) {
                inFlight = false;
                for (Integer pendingId : pending) requested.remove(pendingId);
                pending.clear();
                retries.clear();
            }
        }
    }

    private long retryDelay(String message, int attempt) {
        if (message != null) {
            Matcher matcher = RETRY_AFTER.matcher(message);
            if (matcher.find()) {
                try {
                    long seconds = Long.parseLong(matcher.group(1));
                    // Honor Telegram's explicit flood wait even when it exceeds
                    // the local retry ceiling; saturate instead of overflowing.
                    long serverDelay = seconds > Long.MAX_VALUE / 1_000L
                            ? Long.MAX_VALUE : seconds * 1_000L;
                    return Math.max(1_000L, serverDelay);
                } catch (NumberFormatException ignored) { }
            }
        }
        return Math.min(MAX_BACKOFF_MS, 1_000L << Math.min(attempt, 4));
    }

    private void finishAndContinue(long delayMs) {
        synchronized (this) {
            if (closed) { inFlight = false; return; }
            if (pending.isEmpty()) { inFlight = false; return; }
        }
        scheduleRequest(delayMs);
    }

    public synchronized void close() {
        closed = true;
        pending.clear();
        requested.clear();
        completed.clear();
        retries.clear();
        inFlight = false;
        scheduler.shutdownNow();
    }
}
