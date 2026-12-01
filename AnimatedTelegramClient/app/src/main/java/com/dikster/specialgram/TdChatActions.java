package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Java command layer for archive, pin, unread and mute chat actions. */
public final class TdChatActions {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void request(TdApi.Function<?> function, Callback callback);
    }
    public interface Listener {
        void onRefreshChats();
        default void onOperationError(String message) { }
    }

    private final Requester requester;
    private final Listener listener;

    public TdChatActions(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void archive(long chatId, boolean archived) {
        TdApi.ChatList target = archived ? new TdApi.ChatListArchive() : new TdApi.ChatListMain();
        requester.request(new TdApi.AddChatToList(chatId, target), callback(true));
    }

    public void togglePinned(long chatId, boolean pinned, boolean archived) {
        TdApi.ChatList list = archived ? new TdApi.ChatListArchive() : new TdApi.ChatListMain();
        requester.request(new TdApi.ToggleChatIsPinned(list, chatId, pinned), callback(true));
    }

    public void togglePinnedInFolder(long chatId,boolean pinned,int folderId) {
        if(folderId<=0)return;
        requester.request(new TdApi.ToggleChatIsPinned(new TdApi.ChatListFolder(folderId),chatId,pinned),callback(true));
    }
    public void addToFolder(long chatId,int folderId) {
        if(folderId<=0)return;
        requester.request(new TdApi.AddChatToList(chatId,new TdApi.ChatListFolder(folderId)),callback(true));
    }
    public void deleteHistory(long chatId) {
        if(chatId<=0L)return;
        requester.request(new TdApi.DeleteChatHistory(chatId,true,false),callback(true));
    }

    public void toggleUnread(long chatId, boolean unread) {
        requester.request(new TdApi.ToggleChatIsMarkedAsUnread(chatId, unread), callback(true));
    }

    public void toggleMuted(long chatId, boolean muted) {
        requester.request(new TdApi.GetChat(chatId), new Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.Chat)) {
                    listener.onOperationError("Не удалось получить настройки уведомлений чата");
                    return;
                }
                TdApi.Chat chat = (TdApi.Chat) result;
                TdApi.ChatNotificationSettings settings = chat.notificationSettings;
                if (settings == null) {
                    listener.onOperationError("Настройки уведомлений чата недоступны");
                    return;
                }
                settings.useDefaultMuteFor = false;
                settings.muteFor = muted ? 366 * 24 * 60 * 60 : 0;
                requester.request(new TdApi.SetChatNotificationSettings(chatId, settings), callback(true));
            }
            @Override public void onError(TdApi.Error error) { reportError(error); }
        });
    }

    private Callback callback(boolean refresh) {
        return new Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (result instanceof TdApi.Ok && refresh) listener.onRefreshChats();
            }
            @Override public void onError(TdApi.Error error) { reportError(error); }
        };
    }

    private void reportError(TdApi.Error error) {
        String message = error == null || error.message == null || error.message.trim().isEmpty()
                ? "Не удалось выполнить действие"
                : error.message;
        listener.onOperationError(message);
    }
}
