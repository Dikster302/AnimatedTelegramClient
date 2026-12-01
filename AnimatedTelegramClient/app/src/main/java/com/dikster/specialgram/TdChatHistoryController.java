package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** TDLib chat-history and message-search request coordinator. */
public final class TdChatHistoryController {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }

    private final Requester requester;

    public TdChatHistoryController(Requester requester) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
    }

    public void loadChat(long chatId, Callback callback) {
        send(chatId != 0 ? new TdApi.GetChat(chatId) : null, callback);
    }

    /** Tell TDLib that this conversation is now visible before requesting its history. */
    public void openChat(long chatId, Callback callback) {
        send(chatId != 0 ? new TdApi.OpenChat(chatId) : null, callback);
    }

    /** Release the previous visible conversation when the user leaves it. */
    public void closeChat(long chatId, Callback callback) {
        send(chatId != 0 ? new TdApi.CloseChat(chatId) : null, callback);
    }

    public void loadInitial(long chatId, Callback callback) {
        send(chatId != 0 ? new TdApi.GetChatHistory(chatId, 0, 0, 50, false) : null, callback);
    }

    public void search(long chatId, String query, Callback callback) {
        send(chatId != 0 ? new TdApi.SearchChatMessages(chatId, null,
                query == null ? "" : query.trim(), null, 0L, 0, 50, null) : null, callback);
    }

    public void searchProfileSection(long chatId,String tab,Callback callback) {
        searchProfileSection(chatId,tab,0L,callback);
    }

    public void searchProfileSection(long chatId,String tab,long fromMessageId,Callback callback) {
        TdApi.SearchMessagesFilter filter;
        switch(tab){
            case "Медиа": filter=new TdApi.SearchMessagesFilterPhotoAndVideo();break;
            case "Файлы": filter=new TdApi.SearchMessagesFilterDocument();break;
            case "Ссылки": filter=new TdApi.SearchMessagesFilterUrl();break;
            case "Голосовые": filter=new TdApi.SearchMessagesFilterVoiceNote();break;
            case "Видеокружки": filter=new TdApi.SearchMessagesFilterVideoNote();break;
            case "Музыка": filter=new TdApi.SearchMessagesFilterAudio();break;
            case "GIF": filter=new TdApi.SearchMessagesFilterAnimation();break;
            case "Сохранённое": filter=new TdApi.SearchMessagesFilterEmpty();break;
            case "Избранное":
            case "Закреплённые": filter=new TdApi.SearchMessagesFilterPinned();break;
            default: filter=new TdApi.SearchMessagesFilterEmpty();break;
        }
        send(chatId != 0 ? new TdApi.SearchChatMessages(chatId,null,"",null,fromMessageId,0,50,filter) : null,callback);
    }

    public void loadOlder(long chatId, long oldestMessageId, Callback callback) {
        send(chatId != 0 && oldestMessageId > 0
                ? new TdApi.GetChatHistory(chatId, oldestMessageId, 0, 50, false) : null, callback);
    }

    private void send(TdApi.Function<?> function, Callback callback) {
        if (callback == null) return;
        if (function == null) {
            callback.onError(new TdApi.Error(400, "Некорректные параметры запроса истории"));
            return;
        }
        try {
            requester.send(function, callback);
        } catch (RuntimeException failure) {
            callback.onError(new TdApi.Error(500, failure.getMessage() == null
                    ? "Не удалось выполнить запрос истории" : failure.getMessage()));
        }
    }
}
