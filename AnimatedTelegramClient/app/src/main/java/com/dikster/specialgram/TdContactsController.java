package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Loads Telegram contacts without firing one GetUser request per contact at once.
 * Requests are serialized and paced; IDs are deduplicated during a load.
 */
public final class TdContactsController {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }

    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }

    public interface Listener {
        void onUser(TdApi.User user);
        default void onLoadError(String message) { }
    }

    private static final long REQUEST_GAP_MS = 150L;
    private static final long MAX_BACKOFF_MS = 900_000L;
    private static final int MAX_RETRIES = 5;
    private static final Pattern RETRY_AFTER =
            Pattern.compile("retry after\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
    private final Requester requester;
    private final Listener listener;
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<Long> pending = new ArrayDeque<>();
    private final Set<Long> queued = new HashSet<>();
    private final Set<Long> completedUsers = new HashSet<>();
    private final Map<Long, Integer> retries = new HashMap<>();
    private boolean loading;
    private boolean inFlight;
    private boolean contactsRequested;
    private boolean closed;
    private int contactsRequestRetries;
    private int failedUsers;
    private String lastUserFailure = "";

    public TdContactsController(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void load() {
        synchronized (this) {
            if (closed || contactsRequested) return;
            contactsRequested = true;
            contactsRequestRetries = 0;
        }
        requestContacts();
    }

    private void requestContacts() {
        synchronized (this) { if (closed || !contactsRequested) return; }
        try {
            requester.send(new TdApi.GetContacts(), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    synchronized (TdContactsController.this) {
                        if (closed) return;
                        contactsRequestRetries = 0;
                        if (!(result instanceof TdApi.Users)) contactsRequested = false;
                    }
                    if (!(result instanceof TdApi.Users)) {
                        listener.onLoadError("Telegram вернул некорректный список контактов");
                        return;
                    }
                    long[] ids = ((TdApi.Users) result).userIds;
                    if (ids != null) for (long id : ids) enqueueUser(id);
                }

                @Override public void onError(TdApi.Error error) {
                    long delay = 0L;
                    boolean retry = false;
                    synchronized (TdContactsController.this) {
                        if (closed) return;
                        if (error != null && error.code == 429
                                && contactsRequestRetries < MAX_RETRIES) {
                            contactsRequestRetries++;
                            retry = true;
                            delay = retryDelay(error.message, contactsRequestRetries);
                        } else {
                            contactsRequested = false;
                            contactsRequestRetries = 0;
                        }
                    }
                    if (retry) scheduleContactsRetry(delay);
                    else listener.onLoadError(error == null || error.message == null
                            ? "Не удалось загрузить контакты" : error.message);
                }
            });
        } catch (RuntimeException failure) {
            boolean retry;
            long delay;
            synchronized (this) {
                if (closed) return;
                retry = contactsRequestRetries < MAX_RETRIES;
                if (retry) {
                    contactsRequestRetries++;
                    delay = retryDelay(null, contactsRequestRetries);
                } else {
                    contactsRequested = false;
                    contactsRequestRetries = 0;
                    delay = 0L;
                }
            }
            if (retry) scheduleContactsRetry(delay);
            else listener.onLoadError("Ошибка запроса контактов: "
                    + (failure.getMessage() == null ? "ошибка TDLib" : failure.getMessage()));
        }
    }

    private void scheduleContactsRetry(long delayMs) {
        try {
            scheduler.schedule(this::requestContacts, delayMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            synchronized (this) {
                contactsRequested = false;
                contactsRequestRetries = 0;
                if (closed) return;
            }
            listener.onLoadError("Не удалось повторить загрузку контактов");
        }
    }

    /** Adds a user lookup to the same paced queue used by the contacts screen. */
    public void enqueueUser(long userId) {
        boolean shouldSchedule;
        synchronized (this) {
            if (closed || userId <= 0 || completedUsers.contains(userId) || !queued.add(userId)) return;
            if (!loading && pending.isEmpty()) {
                failedUsers = 0;
                lastUserFailure = "";
            }
            pending.addLast(userId);
            loading = true;
            shouldSchedule = !inFlight;
        }
        if (shouldSchedule) scheduleNext(0L);
    }

    private void scheduleNext(long delayMs) {
        String summary = null;
        synchronized (this) {
            if (closed || !loading || inFlight) return;
            if (pending.isEmpty()) {
                loading = false;
                queued.clear();
                if (failedUsers > 0) {
                    summary = "Не удалось загрузить " + failedUsers + " контактов"
                            + (lastUserFailure.isEmpty() ? "" : ". Последняя ошибка: " + lastUserFailure);
                    failedUsers = 0;
                    lastUserFailure = "";
                }
            } else {
                inFlight = true;
            }
        }
        if (summary != null) {
            listener.onLoadError(summary);
            return;
        }
        synchronized (this) {
            if (closed || !loading || !inFlight) return;
        }
        try {
            scheduler.schedule(this::requestNext, delayMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException failure) {
            synchronized (this) {
                inFlight = false;
                loading = false;
                contactsRequested = false;
                pending.clear();
                queued.clear();
                retries.clear();
                if (closed) return;
            }
            listener.onLoadError("Не удалось запланировать загрузку контактов");
        }
    }

    private void recordUserFailure(String message) {
        synchronized (this) {
            if (closed) return;
            failedUsers++;
            lastUserFailure = message == null ? "" : message;
        }
    }

    private void requestNext() {
        final Long userId;
        synchronized (this) {
            if (closed || !loading) {
                inFlight = false;
                return;
            }
            userId = pending.pollFirst();
            if (userId == null) {
                inFlight = false;
                loading = false;
                queued.clear();
                return;
            }
        }
        try {
            requester.send(new TdApi.GetUser(userId), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    synchronized (TdContactsController.this) {
                        if (closed) return;
                        retries.remove(userId);
                    }
                    if (result instanceof TdApi.User) {
                        synchronized (TdContactsController.this) {
                            if (closed) return;
                            completedUsers.add(userId);
                            queued.remove(userId);
                        }
                        listener.onUser((TdApi.User) result);
                    } else {
                        synchronized (TdContactsController.this) { queued.remove(userId); }
                        recordUserFailure("Telegram не вернул данные контакта (ID " + userId + ")");
                    }
                    completeOne(REQUEST_GAP_MS);
                }

                @Override public void onError(TdApi.Error error) {
                    long delay = REQUEST_GAP_MS;
                    boolean reportFailure = false;
                    synchronized (TdContactsController.this) {
                        if (closed) { inFlight = false; return; }
                        if (error != null && error.code == 429) {
                            int attempt = retries.getOrDefault(userId, 0) + 1;
                            if (attempt <= MAX_RETRIES) {
                                retries.put(userId, attempt);
                                pending.addFirst(userId);
                                delay = retryDelay(error.message, attempt);
                            } else {
                                retries.remove(userId);
                                queued.remove(userId);
                                reportFailure = true;
                            }
                        } else {
                            retries.remove(userId);
                            queued.remove(userId);
                            reportFailure = true;
                        }
                    }
                    if (reportFailure) recordUserFailure("Не удалось загрузить контакт (ID " + userId
                            + "): " + (error == null || error.message == null
                            ? "ошибка Telegram" : error.message));
                    completeOne(delay);
                }
            });
        } catch (RuntimeException failure) {
            synchronized (this) {
                retries.remove(userId);
                queued.remove(userId);
            }
            recordUserFailure("Ошибка запроса контакта (ID " + userId + "): "
                    + (failure.getMessage() == null ? "ошибка TDLib" : failure.getMessage()));
            completeOne(REQUEST_GAP_MS);
        }
    }

    private void completeOne(long delayMs) {
        synchronized (this) {
            inFlight = false;
            if (closed || !loading) return;
        }
        scheduleNext(delayMs);
    }

    private long retryDelay(String message, int attempt) {
        if (message != null) {
            Matcher matcher = RETRY_AFTER.matcher(message);
            if (matcher.find()) {
                try {
                    long seconds = Long.parseLong(matcher.group(1));
                    if (seconds >= MAX_BACKOFF_MS / 1_000L) return MAX_BACKOFF_MS;
                    return Math.max(1_000L, seconds * 1_000L);
                } catch (NumberFormatException ignored) { }
            }
        }
        return Math.min(MAX_BACKOFF_MS, 1_000L << Math.min(attempt, 4));
    }

    private synchronized void finish() {
        loading = false;
        inFlight = false;
        pending.clear();
        queued.clear();
        retries.clear();
    }

    public synchronized void close() {
        closed = true;
        loading = false;
        inFlight = false;
        pending.clear();
        queued.clear();
        completedUsers.clear();
        retries.clear();
        scheduler.shutdownNow();
    }
}
