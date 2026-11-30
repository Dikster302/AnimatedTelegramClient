package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.List;
import android.icu.text.BreakIterator;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Schedules incremental edits at the requested 40 ms per grapheme for animated text sending. */
public final class TdAnimatedMessageController implements AutoCloseable {
    public interface ResultCallback {
        void onResult(TdApi.Object result);
        default void onError(TdApi.Error error) { }
    }
    public interface Requester {
        void send(TdApi.Function<?> function, ResultCallback callback, boolean reportError);
    }
    public interface SendListener {
        void onSent(TdApi.Message message, List<String> characters);
    }
    public interface TextProgressListener {
        void onTextProgress(long chatId, long messageId, String text);
        default void onTextProgressError(long chatId, long messageId, TdApi.Error error) { }
    }

    // User-requested typing cadence: one complete grapheme every 40 ms.
    private static final long STEP_DELAY_MS = 40L;
    private static final long MAX_RETRY_DELAY_MS = 900_000L;
    private static final int MAX_RETRIES = 5;
    private static final Pattern RETRY_AFTER =
            Pattern.compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)", Pattern.CASE_INSENSITIVE);
    private final Requester requester;
    private final TextProgressListener progressListener;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "specialgram-animated-message");
        thread.setDaemon(true);
        return thread;
    });

    public TdAnimatedMessageController(Requester requester, TextProgressListener progressListener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
        this.progressListener = progressListener;
    }

    public void sendAnimated(long chatId, String text, Long replyToMessageId, SendListener listener) {
        String value = text == null ? "" : text;
        if (chatId <= 0 || value.trim().isEmpty()) return;
        List<String> characters = splitGraphemes(value);
        if (characters.isEmpty()) return;
        TdApi.InputMessageReplyTo reply = replyToMessageId == null ? null
                : new TdApi.InputMessageReplyToMessage(replyToMessageId, null, 0, null);
        TdApi.InputMessageText content = new TdApi.InputMessageText(
                new TdApi.FormattedText(characters.get(0), null), null, true);
        requester.send(new TdApi.SendMessage(chatId, null, reply, null, null, content),
                new ResultCallback() {
                    @Override public void onResult(TdApi.Object result) {
                        if (result instanceof TdApi.Message && listener != null)
                            listener.onSent((TdApi.Message) result, characters);
                    }
                }, true);
    }

    public void schedule(long chatId, long messageId, List<String> characters) {
        if (chatId <= 0 || messageId <= 0 || characters == null || characters.size() < 2) return;
        scheduleStep(chatId, messageId, characters, 1, 0, STEP_DELAY_MS);
    }

    /** Sends each edit only after the previous TDLib request has completed. */
    private void scheduleStep(long chatId, long messageId, List<String> characters,
                              int index, int attempt, long delayMs) {
        if (index >= characters.size()) return;
        try {
            scheduler.schedule(() -> {
                StringBuilder builder = new StringBuilder();
                for (int i = 0; i <= index; i++) builder.append(characters.get(i));
                String value = builder.toString();

                TdApi.InputMessageText content = new TdApi.InputMessageText(
                        new TdApi.FormattedText(value, null), null, true);
                try {
                    requester.send(new TdApi.EditMessageText(chatId, messageId, null, content),
                            new ResultCallback() {
                                @Override public void onResult(TdApi.Object result) {
                                    if (result instanceof TdApi.Error) {
                                        retryOrStop(chatId, messageId, characters, index, attempt,
                                                (TdApi.Error) result);
                                        return;
                                    }
                                    if (progressListener != null)
                                        progressListener.onTextProgress(chatId, messageId, value);
                                    if (index + 1 < characters.size())
                                        scheduleStep(chatId, messageId, characters, index + 1,
                                                0, STEP_DELAY_MS);
                                }

                                @Override public void onError(TdApi.Error error) {
                                    retryOrStop(chatId, messageId, characters, index, attempt, error);
                                }
                            }, false);
                } catch (RuntimeException rejected) {
                    retryOrStop(chatId, messageId, characters, index, attempt,
                            new TdApi.Error(500, rejected.getMessage() == null
                                    ? "Не удалось обновить текст сообщения" : rejected.getMessage()));
                }
            }, Math.max(0L, delayMs), TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            // The queue is shutting down; do not crash the UI thread.
        }
    }

    /** Use ICU's extended grapheme boundaries so emoji/ZWJ sequences are never split. */
    private static List<String> splitGraphemes(String value) {
        java.util.ArrayList<String> result = new java.util.ArrayList<>();
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(value);
        int start = iterator.first();
        for (int end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next())
            result.add(value.substring(start, end));
        return result;
    }

    private void retryOrStop(long chatId, long messageId, List<String> characters,
                             int index, int attempt, TdApi.Error error) {
        if (error == null) return;
        if (attempt >= MAX_RETRIES
                || (error.code != 429 && error.code != 420 && error.code < 500)) {
            // Never leave a delivered message permanently truncated when an intermediate
            // edit is rejected. Fall back to the complete text in one final edit.
            finishWithFullText(chatId, messageId, characters, error, 0);
            return;
        }
        int nextAttempt = attempt + 1;
        scheduleStep(chatId, messageId, characters, index, nextAttempt,
                retryDelay(error.message, nextAttempt));
    }

    private void finishWithFullText(long chatId, long messageId, List<String> characters,
                                    TdApi.Error originalError, int attempt) {
        StringBuilder builder = new StringBuilder();
        for (String character : characters) builder.append(character);
        String fullText = builder.toString();
        TdApi.InputMessageText content = new TdApi.InputMessageText(
                new TdApi.FormattedText(fullText, null), null, true);
        try {
            requester.send(new TdApi.EditMessageText(chatId, messageId, null, content),
                    new ResultCallback() {
                        @Override public void onResult(TdApi.Object result) {
                            if (result instanceof TdApi.Error) {
                                TdApi.Error failure = (TdApi.Error) result;
                                if (isMessageAlreadyComplete(failure)) {
                                    if (progressListener != null)
                                        progressListener.onTextProgress(chatId, messageId, fullText);
                                } else if (isRetryable(failure) && attempt < MAX_RETRIES) {
                                    retryFullText(chatId, messageId, characters, failure, attempt + 1);
                                } else if (progressListener != null) {
                                    progressListener.onTextProgressError(chatId, messageId, failure);
                                }
                            } else if (progressListener != null) {
                                progressListener.onTextProgress(chatId, messageId, fullText);
                            }
                        }

                        @Override public void onError(TdApi.Error error) {
                            if (isRetryable(error) && attempt < MAX_RETRIES) {
                                retryFullText(chatId, messageId, characters, error, attempt + 1);
                            } else if (progressListener != null) {
                                progressListener.onTextProgressError(chatId, messageId,
                                        error == null ? originalError : error);
                            }
                        }
                    }, false);
        } catch (RuntimeException rejected) {
            if (isRetryable(originalError) && attempt < MAX_RETRIES) {
                retryFullText(chatId, messageId, characters, originalError, attempt + 1);
            } else if (progressListener != null) {
                progressListener.onTextProgressError(chatId, messageId, originalError);
            }
        }
    }

    private void retryFullText(long chatId, long messageId, List<String> characters,
                               TdApi.Error error, int attempt) {
        try {
            scheduler.schedule(() -> finishWithFullText(chatId, messageId, characters,
                    error, attempt), retryDelay(error == null ? null : error.message, attempt),
                    TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            if (progressListener != null)
                progressListener.onTextProgressError(chatId, messageId, error);
        }
    }

    private static boolean isRetryable(TdApi.Error error) {
        return error != null && (error.code == 429 || error.code == 420
                || error.code == 408 || error.code >= 500);
    }

    private static boolean isMessageAlreadyComplete(TdApi.Error error) {
        if (error == null || error.message == null) return false;
        String message = error.message.toLowerCase(Locale.ROOT);
        return message.contains("message not modified")
                || message.contains("message is not modified");
    }

    private static long retryDelay(String message, int attempt) {
        if (message != null) {
            Matcher matcher = RETRY_AFTER.matcher(message);
            if (matcher.find()) {
                try {
                    long seconds = Long.parseLong(matcher.group(1));
                    // Explicit Telegram flood waits are authoritative; only locally
                    // calculated exponential delays use MAX_RETRY_DELAY_MS.
                    long serverDelay = seconds > Long.MAX_VALUE / 1_000L
                            ? Long.MAX_VALUE : seconds * 1_000L;
                    return Math.max(1_000L, serverDelay);
                } catch (NumberFormatException ignored) { }
            }
        }
        return Math.min(MAX_RETRY_DELAY_MS, 500L << Math.min(attempt, 7));
    }

    @Override public void close() {
        scheduler.shutdownNow();
    }
}
