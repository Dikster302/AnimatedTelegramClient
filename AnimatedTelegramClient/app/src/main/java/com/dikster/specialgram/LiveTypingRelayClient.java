package com.dikster.specialgram;

import android.os.Handler;
import android.os.Looper;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Ephemeral WebSocket transport for Live Typing.
 *
 * Draft text is kept only in memory and is never logged or written to disk.
 * The JWT must come from a trusted issuer; signing secrets must never ship in the APK.
 */
public final class LiveTypingRelayClient {
    public interface Listener {
        void onDraft(String text, long expiresInMs);
        void onCleared();
        void onConnectionChanged(boolean connected);
        void onError(String reason);
    }

    private static final int MAX_TEXT_BYTES = 4096;
    private static final long MIN_SEND_INTERVAL_MS = 45L;
    private static final long DEFAULT_PREVIEW_TTL_MS = 12_000L;

    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build();
    private final Handler main = new Handler(Looper.getMainLooper());

    private WebSocket socket;
    private volatile Listener listener;
    private long lastSentAt;
    private volatile boolean closed = true;
    private boolean connected;
    private String pendingDraft;
    private final Runnable flushPending = this::flushPendingDraft;

    /** Opens an authenticated WSS connection. Only HTTPS/WSS endpoints are accepted. */
    public synchronized boolean connect(String endpoint, String shortLivedToken, Listener callback) {
        closeInternal(true);
        listener = callback;
        okhttp3.HttpUrl parsedEndpoint = endpoint == null ? null : okhttp3.HttpUrl.parse(endpoint);
        if (parsedEndpoint == null || !"wss".equals(parsedEndpoint.scheme())
                || !parsedEndpoint.username().isEmpty() || !parsedEndpoint.password().isEmpty()
                || parsedEndpoint.query() != null || parsedEndpoint.fragment() != null
                || parsedEndpoint.pathSegments().size() != 1
                || !"live-typing".equals(parsedEndpoint.pathSegments().get(0))
                || shortLivedToken == null || shortLivedToken.trim().isEmpty()) {
            postError(callback, "Для Live Typing нужен WSS-адрес /live-typing без параметров и токен доступа");
            return false;
        }
        closed = false;
        connected = false;
        lastSentAt = 0L;
        Request request = new Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer " + shortLivedToken)
                .build();
        socket = http.newWebSocket(request, new WebSocketListener() {
            @Override public void onOpen(WebSocket webSocket, Response response) {
                synchronized (LiveTypingRelayClient.this) {
                    if (closed || socket != webSocket) {
                        webSocket.close(1000, "session replaced");
                        return;
                    }
                    connected = true;
                }
                postConnection(true);
                synchronized (LiveTypingRelayClient.this) { scheduleFlush(); }
            }

            @Override public void onMessage(WebSocket webSocket, String text) {
                handleIncoming(webSocket, text);
            }

            @Override public void onMessage(WebSocket webSocket, ByteString bytes) {
                handleIncoming(webSocket, bytes.utf8());
            }

            @Override public void onClosing(WebSocket webSocket, int code, String reason) {
                webSocket.close(code, reason);
            }

            @Override public void onClosed(WebSocket webSocket, int code, String reason) {
                boolean notify;
                synchronized (LiveTypingRelayClient.this) {
                    if (socket != webSocket) return;
                    notify = connected;
                    connected = false;
                    closed = true;
                    pendingDraft = null;
                    main.removeCallbacks(flushPending);
                    socket = null;
                }
                postCleared();
                if (notify) postConnection(false);
            }

            @Override public void onFailure(WebSocket webSocket, Throwable error, Response response) {
                boolean notify;
                synchronized (LiveTypingRelayClient.this) {
                    if (socket != webSocket) return;
                    notify = connected;
                    connected = false;
                    closed = true;
                    pendingDraft = null;
                    main.removeCallbacks(flushPending);
                    socket = null;
                }
                postCleared();
                if (notify) postConnection(false);
                postError(listener, "Соединение Live Typing потеряно");
            }
        });
        return true;
    }

    /** Queues the newest draft; intermediate keystrokes may be coalesced. */
    public synchronized void sendDraft(String text) {
        if (closed || text == null || text.isEmpty()) {
            if (text == null || text.isEmpty()) clear();
            return;
        }
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
            clear();
            postError(listener, "Текст для Live Typing слишком большой");
            return;
        }
        pendingDraft = text;
        scheduleFlush();
    }

    /** Immediately discards any pending draft and asks the peer to clear its preview. */
    public synchronized void clear() {
        pendingDraft = null;
        main.removeCallbacks(flushPending);
        if (closed || socket == null || !connected) return;
        try {
            socket.send(new JSONObject().put("type", "clear").toString());
            lastSentAt = android.os.SystemClock.elapsedRealtime();
        } catch (JSONException ignored) {
            // Constant packet; no user content is involved.
        }
    }

    /** Clears peer preview and closes the socket. Safe to call more than once. */
    public synchronized void close() {
        closeInternal(true);
    }

    private void closeInternal(boolean notifyPeer) {
        WebSocket old = socket;
        boolean wasConnected = connected;
        closed = true;
        connected = false;
        pendingDraft = null;
        main.removeCallbacks(flushPending);
        socket = null;
        if (old != null) {
            if (notifyPeer && wasConnected) {
                old.send("{\"type\":\"clear\"}");
            }
            old.close(1000, "Live Typing stopped");
        }
        if (wasConnected) postConnection(false);
        postCleared();
    }

    private void scheduleFlush() {
        if (!connected || socket == null || pendingDraft == null) return;
        long elapsed = android.os.SystemClock.elapsedRealtime() - lastSentAt;
        long delay = Math.max(0L, MIN_SEND_INTERVAL_MS - elapsed);
        main.removeCallbacks(flushPending);
        if (delay == 0L) main.post(flushPending);
        else main.postDelayed(flushPending, delay);
    }

    private void flushPendingDraft() {
        synchronized (this) {
            if (closed || !connected || socket == null || pendingDraft == null) return;
            long elapsed = android.os.SystemClock.elapsedRealtime() - lastSentAt;
            if (elapsed < MIN_SEND_INTERVAL_MS) {
                main.postDelayed(flushPending, MIN_SEND_INTERVAL_MS - elapsed);
                return;
            }
            String text = pendingDraft;
            pendingDraft = null;
            try {
                boolean sent = socket.send(new JSONObject()
                        .put("type", "draft")
                        .put("text", text)
                        .toString());
                if (sent) lastSentAt = android.os.SystemClock.elapsedRealtime();
                else pendingDraft = text;
            } catch (JSONException ignored) {
                pendingDraft = text;
            }
        }
    }

    private void handleIncoming(WebSocket source, String raw) {
        synchronized (this) {
            if (closed || socket != source || raw == null
                    || raw.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES + 256) return;
        }
        try {
            JSONObject packet = new JSONObject(raw);
            String type = packet.optString("type", "");
            if ("clear".equals(type)) {
                postCleared();
            } else if ("draft".equals(type)) {
                String text = packet.optString("text", "");
                if (text.isEmpty() || text.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) return;
                long ttl = packet.optLong("expiresInMs", DEFAULT_PREVIEW_TTL_MS);
                ttl = Math.max(1000L, Math.min(DEFAULT_PREVIEW_TTL_MS, ttl));
                Listener target = listener;
                if (target != null) {
                    final long safeTtl = ttl;
                    main.post(() -> {
                        if (!closed && listener == target) target.onDraft(text, safeTtl);
                    });
                }
            }
        } catch (JSONException ignored) {
            // Ignore malformed relay packets; never log their content.
        }
    }

    private void postConnection(boolean value) {
        Listener target = listener;
        if (target != null) main.post(() -> {
            if (listener == target) target.onConnectionChanged(value);
        });
    }

    private void postCleared() {
        Listener target = listener;
        if (target != null) main.post(() -> {
            if (listener == target) target.onCleared();
        });
    }

    private void postError(Listener target, String reason) {
        if (target != null) main.post(() -> {
            if (listener == target) target.onError(reason);
        });
    }
}
