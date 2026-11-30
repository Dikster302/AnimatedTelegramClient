package com.dikster.specialgram;

import android.os.Handler;
import android.os.Looper;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import org.json.JSONObject;
import java.util.concurrent.TimeUnit;

/**
 * Ephemeral Live Typing transport. It never writes draft payloads to disk or logs.
 * A short-lived token must be issued by the trusted backend; never embed a signing secret in the APK.
 */
public final class LiveTypingRelayClient {
    public interface Listener {
        void onDraft(String text, long expiresInMs);
        void onCleared();
        void onConnectionChanged(boolean connected);
        void onError(String reason);
    }

    private static final int MAX_TEXT_LENGTH = 4096;
    private static final long MIN_SEND_INTERVAL_MS = 45L;
    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build();
    private final Handler main = new Handler(Looper.getMainLooper());
    private WebSocket socket;
    private Listener listener;
    private long lastSentAt;
    private boolean closed = true;

    public synchronized void connect(String endpoint, String shortLivedToken, Listener callback) {
        closeInternal(false);
        listener = callback;
        if (endpoint == null || !endpoint.startsWith("wss://")
                || shortLivedToken == null || shortLivedToken.trim().isEmpty()) {
            notifyError("Для Живого набора нужен защищённый адрес WSS и временный токен доступа");
            return;
        }
        closed = false;
        Request request = new Request.Builder().url(endpoint)
                .header("Authorization", "Bearer " + shortLivedToken.trim()).build();
        socket = http.newWebSocket(request, new WebSocketListener() {
            @Override public void onOpen(WebSocket webSocket, Response response) {
                main.post(() -> { if (!closed && listener != null) listener.onConnectionChanged(true); });
            }
            @Override public void onMessage(WebSocket webSocket, String text) {
                try {
                    JSONObject packet = new JSONObject(text);
                    String type = packet.optString("type", "");
                    if ("clear".equals(type)) {
                        main.post(() -> { if (listener != null) listener.onCleared(); });
                    } else if ("draft".equals(type)) {
                        String value = packet.optString("text", "");
                        if (value.length() > MAX_TEXT_LENGTH) return;
                        long ttl = Math.max(1000L, Math.min(12000L, packet.optLong("expiresInMs", 12000L)));
                        main.post(() -> { if (listener != null) listener.onDraft(value, ttl); });
                    }
                } catch (Exception ignored) {
                    // Deliberately do not log packet contents.
                }
            }
            @Override public void onMessage(WebSocket webSocket, ByteString bytes) {
                webSocket.close(1003, "text frames only");
            }
            @Override public void onFailure(WebSocket webSocket, Throwable t, Response response) {
                main.post(() -> {
                    if (listener != null) {
                        listener.onConnectionChanged(false);
                        listener.onError("Соединение Живого набора потеряно");
                    }
                });
            }
            @Override public void onClosed(WebSocket webSocket, int code, String reason) {
                main.post(() -> { if (listener != null) listener.onConnectionChanged(false); });
            }
        });
    }

    public synchronized void sendDraft(String value) {
        if (closed || socket == null) return;
        String text = value == null ? "" : value;
        if (text.isEmpty()) { clear(); return; }
        if (text.length() > MAX_TEXT_LENGTH) text = text.substring(0, MAX_TEXT_LENGTH);
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastSentAt < MIN_SEND_INTERVAL_MS) return;
        lastSentAt = now;
        try {
            JSONObject packet = new JSONObject();
            packet.put("type", "draft");
            packet.put("text", text);
            socket.send(packet.toString());
        } catch (Exception ignored) { }
    }

    public synchronized void clear() {
        if (socket == null || closed) return;
        try {
            JSONObject packet = new JSONObject();
            packet.put("type", "clear");
            socket.send(packet.toString());
        } catch (Exception ignored) { }
    }

    public synchronized void disconnect() {
        clear();
        closeInternal(true);
    }

    private synchronized void closeInternal(boolean notify) {
        closed = true;
        WebSocket old = socket;
        socket = null;
        if (old != null) old.close(1000, "chat closed");
        if (notify && listener != null) main.post(() -> listener.onConnectionChanged(false));
    }

    private void notifyError(String reason) {
        main.post(() -> { if (listener != null) listener.onError(reason); });
    }
}
