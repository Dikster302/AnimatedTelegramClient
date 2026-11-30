package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** TDLib story publishing and interaction requests. */
public final class TdStoryActionsController {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }
    public interface Listener {
        void onStoryPosted(TdApi.Story story);
        void onValidationError(String message);
        default void onOperationError(String message) { }
    }

    private final Requester requester;
    private final Listener listener;

    public TdStoryActionsController(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void open(long chatId, int storyId) {
        safeSend(new TdApi.OpenStory(chatId, storyId), emptyCallback("Не удалось открыть историю"));
    }

    public void close(long chatId, int storyId) {
        // Closing the viewer is best-effort; stories can expire or be deleted while open.
        safeSend(new TdApi.CloseStory(chatId, storyId), new Callback() {
            @Override public void onResult(TdApi.Object result) { }
            @Override public void onError(TdApi.Error error) { }
        });
    }

    public void react(long chatId, int storyId, String emoji) {
        if (chatId == 0L || storyId <= 0) {
            listener.onOperationError("Не удалось определить историю для реакции");
            return;
        }
        // Story reactions are restricted by Telegram's current allow-list. Fetch it
        // before sending, otherwise a hard-coded heart can be rejected with TDLib 400.
        safeSend(new TdApi.GetStoryAvailableReactions(5), new Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.AvailableReactions)) {
                    listener.onOperationError("Telegram не вернул список доступных реакций");
                    return;
                }
                TdApi.AvailableReaction selected = chooseStoryReaction(
                        (TdApi.AvailableReactions) result, emoji);
                if (selected == null || selected.type == null) {
                    listener.onOperationError("Для этой истории сейчас нет доступных реакций");
                    return;
                }
                safeSend(new TdApi.SetStoryReaction(chatId, storyId, selected.type, true),
                        new Callback() {
                            @Override public void onResult(TdApi.Object value) {
                                if (!(value instanceof TdApi.Ok))
                                    listener.onOperationError("Telegram не подтвердил отправку реакции");
                            }
                            @Override public void onError(TdApi.Error error) {
                                String message = error == null || error.message == null
                                        ? "" : error.message.toLowerCase(java.util.Locale.ROOT);
                                if (error != null && error.code == 400
                                        && message.contains("reaction")
                                        && message.contains("available for the story")) {
                                    listener.onOperationError("Telegram не разрешает эту реакцию для истории");
                                    return;
                                }
                                listener.onOperationError(error == null || error.message == null
                                        ? "Не удалось отправить реакцию на историю" : error.message);
                            }
                        });
            }
            @Override public void onError(TdApi.Error error) {
                listener.onOperationError(error == null || error.message == null
                        ? "Не удалось получить доступные реакции" : error.message);
            }
        });
    }

    private static TdApi.AvailableReaction chooseStoryReaction(
            TdApi.AvailableReactions available, String preferredEmoji) {
        if (available == null) return null;
        TdApi.AvailableReaction match = findEmoji(available.topReactions, preferredEmoji);
        if (match == null) match = findEmoji(available.recentReactions, preferredEmoji);
        if (match == null) match = findEmoji(available.popularReactions, preferredEmoji);
        return match;
    }

    private static TdApi.AvailableReaction findEmoji(
            TdApi.AvailableReaction[] values, String emoji) {
        if (values == null || emoji == null || emoji.trim().isEmpty()) return null;
        for (TdApi.AvailableReaction value : values) {
            if (value == null || value.needsPremium
                    || !(value.type instanceof TdApi.ReactionTypeEmoji)) continue;
            if (emoji.equals(((TdApi.ReactionTypeEmoji) value.type).emoji)) return value;
        }
        return null;
    }

    public void postPhoto(long userId, String path, String caption) {
        postPhoto(userId, path, caption, 1);
    }

    public void postPhoto(long userId, String path, String caption, int privacyMode) {
        postPhoto(userId, path, caption, privacyMode, 86400);
    }

    public void postPhoto(long userId, String path, String caption, int privacyMode, int activePeriod) {
        postPhoto(userId, path, caption, privacyMode, activePeriod, new long[0], new long[0]);
    }

    public void postPhoto(long userId, String path, String caption, int privacyMode,
                          int activePeriod, long[] selectedUserIds, long[] excludedUserIds) {
        if (userId <= 0 || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) {
            listener.onValidationError("Фотография для истории не найдена");
            return;
        }
        TdApi.InputStoryContent content =
                new TdApi.InputStoryContentPhoto(new TdApi.InputFileLocal(path), new int[0]);
        String value = caption == null ? "" : caption.trim();
        TdApi.FormattedText text = value.isEmpty() ? null : new TdApi.FormattedText(value, null);
        post(userId, content, text, path, privacyMode, activePeriod, selectedUserIds, excludedUserIds);
    }

    public void postVideo(long userId, String path, double duration) {
        postVideo(userId, path, duration, "", 1);
    }

    public void postVideo(long userId, String path, double duration, String caption) {
        postVideo(userId, path, duration, caption, 1);
    }

    public void postVideo(long userId, String path, double duration, String caption, int privacyMode) {
        postVideo(userId, path, duration, caption, privacyMode, 86400);
    }

    public void postVideo(long userId, String path, double duration, String caption, int privacyMode, int activePeriod) {
        if (userId <= 0 || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) {
            listener.onValidationError("Видео для истории не найдено");
            return;
        }
        if (Double.isNaN(duration) || Double.isInfinite(duration)
                || duration < 1.0 || duration > 60.0) {
            listener.onValidationError("Длительность видеоистории должна быть от 1 до 60 секунд");
            return;
        }
        TdApi.InputStoryContentVideo content =
                new TdApi.InputStoryContentVideo(new TdApi.InputFileLocal(path),
                        new int[0], duration, 0.0, false);
        String value = caption == null ? "" : caption.trim();
        TdApi.FormattedText text = value.isEmpty() ? null : new TdApi.FormattedText(value, null);
        post(userId, content, text, path, privacyMode, activePeriod, new long[0], new long[0]);
    }

    public void postVideo(long userId, String path, double duration, String caption,
                          int privacyMode, int activePeriod, long[] selectedUserIds, long[] excludedUserIds) {
        if (userId <= 0 || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) {
            listener.onValidationError("Видео для истории не найдено");
            return;
        }
        if (Double.isNaN(duration) || Double.isInfinite(duration)
                || duration < 1.0 || duration > 60.0) {
            listener.onValidationError("Длительность видеоистории должна быть от 1 до 60 секунд");
            return;
        }
        TdApi.InputStoryContent content = new TdApi.InputStoryContentVideo(
                new TdApi.InputFileLocal(path), new int[0], duration, 0.0, false);
        String value = caption == null ? "" : caption.trim();
        TdApi.FormattedText text = value.isEmpty() ? null : new TdApi.FormattedText(value, null);
        post(userId, content, text, path, privacyMode, activePeriod, selectedUserIds, excludedUserIds);
    }

    private void postPhoto(long userId, TdApi.InputStoryContent content,
                           TdApi.FormattedText caption, String temporaryPath, int privacyMode) {
        post(userId, content, caption, temporaryPath, privacyMode, 86400, new long[0], new long[0]);
    }

    private void post(long userId, TdApi.InputStoryContent content, TdApi.FormattedText caption,
                      String temporaryPath, int privacyMode, int activePeriod,
                      long[] selectedUserIds, long[] excludedUserIds) {
        if (activePeriod != 21600 && activePeriod != 43200
                && activePeriod != 86400 && activePeriod != 172800) {
            listener.onValidationError("Недопустимый срок хранения истории");
            deleteTemporaryFile(temporaryPath);
            return;
        }
        long[] selected = validUserIds(selectedUserIds);
        long[] excluded = validUserIds(excludedUserIds);
        TdApi.StoryPrivacySettings privacy;
        switch (privacyMode) {
            case 0: privacy = new TdApi.StoryPrivacySettingsEveryone(new long[0]); break;
            case 2: privacy = new TdApi.StoryPrivacySettingsCloseFriends(); break;
            case 3:
                if (selected.length == 0) {
                    listener.onValidationError("Для выбранной аудитории укажи хотя бы одного пользователя");
                    deleteTemporaryFile(temporaryPath);
                    return;
                }
                privacy = new TdApi.StoryPrivacySettingsSelectedUsers(selected);
                break;
            case 4:
                if (excluded.length == 0) {
                    listener.onValidationError("Для исключений укажи хотя бы одного пользователя");
                    deleteTemporaryFile(temporaryPath);
                    return;
                }
                privacy = new TdApi.StoryPrivacySettingsEveryone(excluded);
                break;
            case 5:
                if (excluded.length == 0) {
                    listener.onValidationError("Для исключений укажи хотя бы одного пользователя");
                    deleteTemporaryFile(temporaryPath);
                    return;
                }
                privacy = new TdApi.StoryPrivacySettingsContacts(excluded);
                break;
            default: privacy = new TdApi.StoryPrivacySettingsContacts(new long[0]); break;
        }
        safeSend(new TdApi.PostStory(userId, content, null, caption, null,
                privacy, new int[0], activePeriod, null, false, false), new Callback() {
            @Override public void onResult(TdApi.Object result) {
                deleteTemporaryFile(temporaryPath);
                if (result instanceof TdApi.Story) listener.onStoryPosted((TdApi.Story) result);
                else listener.onOperationError("Telegram не подтвердил публикацию истории");
            }
            @Override public void onError(TdApi.Error error) {
                deleteTemporaryFile(temporaryPath);
                listener.onOperationError(error == null || error.message == null
                        ? "Не удалось опубликовать историю" : error.message);
            }
        });
    }

    private static long[] validUserIds(long[] source) {
        if (source == null || source.length == 0) return new long[0];
        java.util.LinkedHashSet<Long> ids = new java.util.LinkedHashSet<>();
        for (long id : source) if (id > 0) ids.add(id);
        long[] result = new long[ids.size()];
        int index = 0;
        for (Long id : ids) result[index++] = id;
        return result;
    }

    /** Converts synchronous dispatcher failures into the same callback path as TDLib errors. */
    private void safeSend(TdApi.Function<?> function, Callback callback) {
        try {
            requester.send(function, callback);
        } catch (RuntimeException failure) {
            String message = failure.getMessage();
            callback.onError(new TdApi.Error(500, message == null || message.trim().isEmpty()
                    ? "Не удалось отправить запрос Telegram" : message));
        }
    }

    private static void deleteTemporaryFile(String path) {
        if (path == null || path.trim().isEmpty()) return;
        try {
            java.io.File file = new java.io.File(path);
            if (file.isFile()) file.delete();
        } catch (RuntimeException ignored) { }
    }

    private Callback emptyCallback(String fallback) {
        return new Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.Ok))
                    listener.onOperationError(fallback);
            }
            @Override public void onError(TdApi.Error error) {
                listener.onOperationError(error == null || error.message == null
                        ? fallback : error.message);
            }
        };
    }
}
