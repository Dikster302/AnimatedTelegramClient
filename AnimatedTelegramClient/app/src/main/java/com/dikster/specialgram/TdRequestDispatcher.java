package com.dikster.specialgram;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;

/** Java-side TDLib request dispatch and diagnostics. */
public final class TdRequestDispatcher {
    public interface Listener {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }

    private final Context app;
    private final Client client;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public TdRequestDispatcher(Context context, Client client) {
        if (context == null) throw new IllegalArgumentException("context == null");
        if (client == null) throw new IllegalArgumentException("client == null");
        this.app = context.getApplicationContext();
        this.client = client;
    }

    public void send(TdApi.Function<?> function, Listener listener) {
        if (listener == null) {
            if (function == null) return;
        }
        if (function == null) {
            if (listener != null) mainHandler.post(() ->
                    listener.onError(new TdApi.Error(400, "TDLib function is null")));
            return;
        }
        try {
            client.send(function, result -> mainHandler.post(() ->
                    dispatchResult(function, listener, result)));
        } catch (RuntimeException failure) {
            if (listener != null) mainHandler.post(() ->
                    listener.onError(new TdApi.Error(500, failure.getMessage() == null
                            ? "TDLib request could not be dispatched" : failure.getMessage())));
        }
    }

    private void dispatchResult(TdApi.Function<?> function, Listener listener, TdApi.Object result) {
        if (result instanceof TdApi.Error) {
            TdApi.Error error = (TdApi.Error) result;
            if (!isExpectedTerminalError(function, error)) {
                DiagnosticsJournal.record(app, function.getClass().getSimpleName(),
                        error.code, error.message);
                FirebaseCrashlytics.getInstance().log("TDLib request failed: "
                        + function.getClass().getSimpleName() + ", code=" + error.code);
                FirebaseCrashlytics.getInstance().setCustomKey(
                        "tdlib_function", function.getClass().getSimpleName());
                FirebaseCrashlytics.getInstance().setCustomKey("tdlib_error_code", error.code);
                if (error.code != 429) {
                    FirebaseCrashlytics.getInstance().recordException(new IllegalStateException(
                            "TDLib request failed: " + function.getClass().getSimpleName()
                                    + ", code=" + error.code));
                }
            }
        }
        if (listener == null) return;
        if (result instanceof TdApi.Error) listener.onError((TdApi.Error) result);
        else listener.onResult(result);
    }

    /**
     * TDLib uses 404 from LoadChats to signal that the requested chat list is exhausted.
     * Story lookups can also legitimately fail when the current account cannot access
     * stories for a particular chat. Neither condition is an application crash.
     */
    private static boolean isExpectedTerminalError(TdApi.Function<?> function, TdApi.Error error) {
        if (error == null) return false;
        if (function instanceof TdApi.LoadChats && error.code == 404) return true;
        if (error.code == 404 && (function instanceof TdApi.GetMessage
                || function instanceof TdApi.GetStory)) return true;
        String message=error.message==null?"":error.message.toLowerCase(java.util.Locale.ROOT);
        if ((function instanceof TdApi.GetChatArchivedStories
                || function instanceof TdApi.GetChatActiveStories)
                && (error.code == 400 || error.code == 404)
                && (message.contains("chat not found") || message.contains("not found")
                || message.contains("cant access the chat") || message.contains("can't access the chat")))
            return true;
        if(function instanceof TdApi.ProcessPushNotification&&error.code==406
                &&(message.contains("unknown chat")
                ||message.contains("reaction notifications are unsupported")
                ||message.contains("phone call notification is not supported")))
            return true;
        if(function instanceof TdApi.SetStoryReaction&&error.code==400
                &&message.contains("reaction")&&message.contains("available for the story"))
            return true;
        if (error.code == 400 && message.contains("cant access the chat")
                && (function instanceof TdApi.GetChatActiveStories
                || function instanceof TdApi.GetChatHistory
                || function instanceof TdApi.GetChat))
            return true;
        if (function instanceof TdApi.RemoveNotification && error.code == 400
                && message.contains("initialization parameters are needed")) return true;
        return function instanceof TdApi.RemoveNotificationGroup
                && error.code == 400
                && message.contains("notification identifier is invalid");
    }
}
