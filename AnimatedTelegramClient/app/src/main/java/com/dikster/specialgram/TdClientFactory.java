package com.dikster.specialgram;

import android.os.Handler;
import android.os.Looper;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/** Creates TDLib client and centralizes callback-failure diagnostics. */
public final class TdClientFactory {
    public interface Listener {
        void onUpdate(TdApi.Object update);
        void onUpdateError(Throwable error);
        void onFatalError(Throwable error);
    }

    private TdClientFactory() { }

    private static final int MAX_UPDATES_PER_MAIN_DRAIN = 48;
    private static final int MAX_PENDING_UPDATES = 512;

    public static Client create(Listener listener) {
        if (listener == null) throw new IllegalArgumentException("listener == null");
        Handler mainHandler = new Handler(Looper.getMainLooper());
        BlockingQueue<TdApi.Object> pendingUpdates = new ArrayBlockingQueue<>(MAX_PENDING_UPDATES);
        AtomicBoolean updateDrainScheduled = new AtomicBoolean(false);

        final Runnable[] drainHolder = new Runnable[1];
        Runnable drainUpdates = new Runnable() {
            @Override public void run() {
                int processed = 0;
                TdApi.Object update;
                while (processed < MAX_UPDATES_PER_MAIN_DRAIN
                        && (update = pendingUpdates.poll()) != null) {
                    try {
                        listener.onUpdate(update);
                    } catch (Throwable error) {
                        recordCallbackFailure("update_dispatch", error);
                        try { listener.onUpdateError(error); }
                        catch (Throwable callbackFailure) {
                            recordCallbackFailure("update_error_callback", callbackFailure);
                        }
                    }
                    processed++;
                }

                if (pendingUpdates.isEmpty()) {
                    updateDrainScheduled.set(false);
                    // Close the race where an update arrives just as the drain becomes idle.
                    if (!pendingUpdates.isEmpty()
                            && updateDrainScheduled.compareAndSet(false, true))
                        mainHandler.post(drainHolder[0]);
                } else {
                    // Yield to input, drawing and animation between bounded update batches.
                    mainHandler.post(drainHolder[0]);
                }
            }
        };
        drainHolder[0] = drainUpdates;

        return Client.create(
                update -> {
                    if (update == null) return;
                    // Apply back-pressure to TDLib's callback thread instead of allowing
                    // an unbounded update backlog to consume the app heap. The main-thread
                    // drain is already scheduled before the queue can reach this limit.
                    boolean interrupted = false;
                    while (true) {
                        try {
                            pendingUpdates.put(update);
                            break;
                        } catch (InterruptedException ignored) {
                            interrupted = true;
                        }
                    }
                    if (interrupted) Thread.currentThread().interrupt();
                    if (updateDrainScheduled.compareAndSet(false, true))
                        mainHandler.post(drainHolder[0]);
                },
                error -> mainHandler.post(() -> {
                    recordCallbackFailure("update_error", error);
                    listener.onUpdateError(error);
                }),
                error -> mainHandler.post(() -> {
                    recordCallbackFailure("fatal_error", error);
                    listener.onFatalError(error);
                }));
    }

    private static void recordCallbackFailure(String type, Throwable error) {
        FirebaseCrashlytics.getInstance().setCustomKey("tdlib_callback", type);
        FirebaseCrashlytics.getInstance().recordException(new IllegalStateException(
                "TDLib " + type + " callback failed", error));
    }
}
