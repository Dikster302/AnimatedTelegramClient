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
    private String pendingDraft;
