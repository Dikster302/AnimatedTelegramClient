package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Regression tests for forced story refreshes racing with active requests. */
public final class TdStoryContentQueueSmoke {
    private TdStoryContentQueueSmoke() { }

    public static void main(String[] args) throws Exception {
        testRefreshDuringSuccessfulRequest();
        testRefreshSurvivesSynchronousSendFailure();
        testRefreshSurvivesUnexpectedResponse();
        System.out.println("Specialgram story queue smoke tests passed");
    }

    private static void testRefreshDuringSuccessfulRequest() throws Exception {
        AtomicReference<TdStoryContentQueue> queueRef = new AtomicReference<>();
        AtomicInteger sends = new AtomicInteger();
        AtomicInteger normalCallbacks = new AtomicInteger();
        AtomicInteger metadataCallbacks = new AtomicInteger();
        CountDownLatch metadataReady = new CountDownLatch(2);

        TdStoryContentQueue queue = new TdStoryContentQueue((function, callback) -> {
            int call = sends.incrementAndGet();
            if (call == 1) queueRef.get().enqueueRefresh(10L, 20);
            callback.onResult(new TdApi.Story());
        }, new TdStoryContentQueue.Listener() {
            @Override public void onStory(TdApi.Story story, boolean viewed) {
                normalCallbacks.incrementAndGet();
            }
            @Override public void onStoryMetadata(TdApi.Story story) {
                metadataCallbacks.incrementAndGet();
                metadataReady.countDown();
            }
        });
        queueRef.set(queue);
        try {
            queue.enqueue(10L, 20, false);
            check(metadataReady.await(6, TimeUnit.SECONDS),
                    "forced refresh after active successful request");
            check(normalCallbacks.get() == 0, "stale response must not update viewed state");
            check(metadataCallbacks.get() >= 2, "both active and forced reads are metadata-only");
            check(sends.get() >= 2, "forced read was dispatched");
        } finally {
            queue.close();
        }
    }

    private static void testRefreshSurvivesSynchronousSendFailure() throws Exception {
        AtomicReference<TdStoryContentQueue> queueRef = new AtomicReference<>();
        AtomicInteger sends = new AtomicInteger();
        AtomicInteger metadataCallbacks = new AtomicInteger();
        CountDownLatch metadataReady = new CountDownLatch(1);

        TdStoryContentQueue queue = new TdStoryContentQueue((function, callback) -> {
            if (sends.incrementAndGet() == 1) {
                queueRef.get().enqueueRefresh(11L, 21);
                throw new IllegalStateException("simulated synchronous send failure");
            }
            callback.onResult(new TdApi.Story());
        }, new TdStoryContentQueue.Listener() {
            @Override public void onStory(TdApi.Story story, boolean viewed) {
                throw new AssertionError("retry must not overwrite viewed state");
            }
            @Override public void onStoryMetadata(TdApi.Story story) {
                metadataCallbacks.incrementAndGet();
                metadataReady.countDown();
            }
        });
        queueRef.set(queue);
        try {
            queue.enqueue(11L, 21, false);
            check(metadataReady.await(6, TimeUnit.SECONDS),
                    "forced refresh after synchronous send failure");
            check(sends.get() >= 2, "request retried after synchronous failure");
            check(metadataCallbacks.get() == 1, "retry delivered metadata-only callback");
        } finally {
            queue.close();
        }
    }

    private static void testRefreshSurvivesUnexpectedResponse() throws Exception {
        AtomicReference<TdStoryContentQueue> queueRef = new AtomicReference<>();
        AtomicInteger sends = new AtomicInteger();
        AtomicInteger metadataCallbacks = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();
        CountDownLatch metadataReady = new CountDownLatch(1);

        TdStoryContentQueue queue = new TdStoryContentQueue((function, callback) -> {
            if (sends.incrementAndGet() == 1) {
                queueRef.get().enqueueRefresh(12L, 22);
                callback.onResult(new TdApi.Error(500, "unexpected response"));
            } else {
                callback.onResult(new TdApi.Story());
            }
        }, new TdStoryContentQueue.Listener() {
            @Override public void onStory(TdApi.Story story, boolean viewed) {
                throw new AssertionError("forced refresh must remain metadata-only");
            }
            @Override public void onStoryMetadata(TdApi.Story story) {
                metadataCallbacks.incrementAndGet();
                metadataReady.countDown();
            }
            @Override public void onError(TdApi.Error error) {
                errors.incrementAndGet();
            }
        });
        queueRef.set(queue);
        try {
            queue.enqueue(12L, 22, false);
            check(metadataReady.await(6, TimeUnit.SECONDS),
                    "forced refresh after unexpected response");
            check(sends.get() >= 2, "forced read retried after unexpected response");
            check(metadataCallbacks.get() == 1, "unexpected response retry stayed metadata-only");
            check(errors.get() == 1, "unexpected response was reported once");
        } finally {
            queue.close();
        }
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError("Failed: " + name);
    }
}
