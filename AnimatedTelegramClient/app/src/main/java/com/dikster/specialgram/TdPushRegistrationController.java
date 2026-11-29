package com.dikster.specialgram;

import android.content.Context;
import org.drinkless.tdlib.TdApi;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Persists and registers the Firebase device token with TDLib. */
public final class TdPushRegistrationController {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }

    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }

    private final Context app;
    private static final long MAX_BACKOFF_MS = 900_000L;
    private static final int MAX_RETRIES = 5;
    private static final Pattern RETRY_AFTER =
            Pattern.compile("retry after\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
    private final Requester requester;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "specialgram-push-registration");
        thread.setDaemon(true);
        return thread;
    });
    private int retryCount;
    private String pendingToken;
    private String registeredToken;
    private boolean inFlight;
    private boolean authorized;
    private boolean closed;

    public TdPushRegistrationController(Context context, Requester requester) {
        if (context == null) throw new IllegalArgumentException("context == null");
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.app = context.getApplicationContext();
        this.requester = requester;
        this.pendingToken = app.getSharedPreferences("push", Context.MODE_PRIVATE)
                .getString("fcm_token", null);
    }

    public synchronized void updateToken(String token, boolean isAuthorized) {
        if (closed || token == null || token.trim().isEmpty()) return;
        if (!token.equals(pendingToken)) retryCount = 0;
        pendingToken = token;
        authorized = isAuthorized;
        app.getSharedPreferences("push", Context.MODE_PRIVATE)
                .edit().putString("fcm_token", token).apply();
        registerIfNeeded();
    }

    public synchronized void onAuthorized() {
        if (closed) return;
        authorized = true;
        registerIfNeeded();
    }

    private synchronized void registerIfNeeded() {
        if (closed || !authorized || inFlight || pendingToken == null
                || pendingToken.isEmpty() || pendingToken.equals(registeredToken)) return;
        final String token = pendingToken;
        inFlight = true;
        try {
            requester.send(new TdApi.RegisterDevice(
                    new TdApi.DeviceTokenFirebaseCloudMessaging(token, true),
                    new long[0]), new Callback() {
                @Override public void onResult(TdApi.Object result) {
                    synchronized (TdPushRegistrationController.this) {
                        inFlight = false;
                        if (closed) return;
                        if (result instanceof TdApi.PushReceiverId || result instanceof TdApi.Ok) {
                            registeredToken = token;
                            retryCount = 0;
                        }
                        if (!token.equals(pendingToken)) registerIfNeeded();
                    }
                }

                @Override public void onError(TdApi.Error error) {
                    synchronized (TdPushRegistrationController.this) {
                        inFlight = false;
                        if (closed) return;
                        if (error != null && error.code == 429) scheduleRetry(error.message);
                    }
                }
            });
        } catch (RuntimeException failure) {
            inFlight = false;
            scheduleRetry(null);
        }
    }

    private void scheduleRetry(String message) {
        if (closed || !authorized || pendingToken == null || retryCount >= MAX_RETRIES) return;
        retryCount++;
        long delay = retryDelay(message, retryCount);
        try {
            scheduler.schedule(() -> {
                synchronized (TdPushRegistrationController.this) {
                    if (closed || !authorized) return;
                    registerIfNeeded();
                }
            }, delay, TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            retryCount = MAX_RETRIES;
        }
    }

    private static long retryDelay(String message, int attempt) {
        if (message != null) {
            Matcher matcher = RETRY_AFTER.matcher(message);
            if (matcher.find()) {
                try {
                    long seconds = Long.parseLong(matcher.group(1));
                    if (seconds >= MAX_BACKOFF_MS / 1000L) return MAX_BACKOFF_MS;
                    return Math.max(1_000L, seconds * 1_000L);
                } catch (NumberFormatException ignored) { }
            }
        }
        return Math.min(MAX_BACKOFF_MS, 1_000L << Math.min(attempt + 1, 10));
    }

    public synchronized void close() {
        if (closed) return;
        closed = true;
        authorized = false;
        inFlight = false;
        scheduler.shutdownNow();
    }
}
