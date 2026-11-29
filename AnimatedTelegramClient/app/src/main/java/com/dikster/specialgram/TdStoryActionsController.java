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
        safeSend(new TdApi.CloseStory(chatId, storyId), emptyCallback("Не удалось закрыть историю"));
    }

    public void react(long chatId, int storyId, String emoji) {
        if(emoji==null||emoji.trim().isEmpty()){
            listener.onValidationError("Выбери реакцию на историю");
            return;
        }
        safeSend(new TdApi.SetStoryReaction(chatId, storyId,
                new TdApi.ReactionTypeEmoji(emoji), true), new Callback(){
            @Override public void onResult(TdApi.Object result){
                if(!(result instanceof TdApi.Ok))
                    listener.onOperationError("Telegram не подтвердил отправку реакции");
            }
            @Override public void onError(TdApi.Error error){
                String message=error==null||error.message==null?"":error.message.toLowerCase(java.util.Locale.ROOT);
                if(error!=null&&error.code==400&&message.contains("reaction")
                        &&message.contains("available for the story")){
                    listener.onOperationError("Для этой истории реакции недоступны");
                    return;
                }
                listener.onOperationError(error==null||error.message==null
                        ?"Не удалось отправить реакцию на историю":error.message);
            }
        });
    }

    public void postPhoto(long userId, String path, String caption) {
        if (userId <= 0 || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) {
            listener.onValidationError("Фотография для истории не найдена");
            return;
        }
        TdApi.InputStoryContentPhoto content =
                new TdApi.InputStoryContentPhoto(new TdApi.InputFileLocal(path), new int[0]);
        String value = caption == null ? "" : caption.trim();
        TdApi.FormattedText text = value.isEmpty() ? null : new TdApi.FormattedText(value, null);
        post(userId, content, text, path);
    }

    public void postVideo(long userId, String path, double duration) {
        if (userId <= 0 || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) {
            listener.onValidationError("Видео для истории не найдено");
            return;
        }
        if (duration <= 0.0 || duration > 60.0) {
            listener.onValidationError("Длительность видеоистории должна быть от 1 до 60 секунд");
            return;
        }
        TdApi.InputStoryContentVideo content =
                new TdApi.InputStoryContentVideo(new TdApi.InputFileLocal(path),
                        new int[0], duration, 0.0, false);
        post(userId, content, null, path);
    }

    private void post(long userId, TdApi.InputStoryContent content, TdApi.FormattedText caption,
                      String temporaryPath) {
        TdApi.StoryPrivacySettings privacy = new TdApi.StoryPrivacySettingsContacts(new long[0]);
        safeSend(new TdApi.PostStory(userId, content, null, caption, null,
                privacy, new int[0], 86400, null, false, false), new Callback() {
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
