package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayDeque;

/**
 * Buffers TDLib updates until all state routers are initialized, then dispatches
 * updates in arrival order. Only queue transitions are protected by the lock;
 * application callbacks never run while holding it.
 */
public final class TdUpdateDispatchQueue {
    public interface Listener {
        void onUpdate(TdApi.Object update);
        default void onDispatchError(TdApi.Object update, RuntimeException error) { }
    }

    private final Object lock = new Object();
    private final ArrayDeque<TdApi.Object> pending = new ArrayDeque<>();
    private final Listener listener;
    private boolean ready;
    private boolean draining;

    public TdUpdateDispatchQueue(Listener listener) {
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.listener = listener;
    }

    public void accept(TdApi.Object update) {
        if (update == null) return;
        synchronized (lock) {
            pending.addLast(update);
            if (!ready || draining) return;
            draining = true;
        }
        drain();
    }

    /** Marks the update graph ready and drains all updates received during setup. */
    public void markReady() {
        synchronized (lock) {
            if (ready) return;
            ready = true;
            if (draining || pending.isEmpty()) return;
            draining = true;
        }
        drain();
    }

    private void drain() {
        while (true) {
            final TdApi.Object update;
            synchronized (lock) {
                update = ready ? pending.pollFirst() : null;
                if (update == null) {
                    draining = false;
                    return;
                }
            }
            try {
                listener.onUpdate(update);
            } catch (RuntimeException failure) {
                try { listener.onDispatchError(update, failure); }
                catch (RuntimeException ignored) { }
            }
        }
    }
}
