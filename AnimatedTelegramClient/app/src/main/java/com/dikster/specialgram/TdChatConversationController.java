package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Owns generation-safe chat opening, history pagination and in-chat search. */
public final class TdChatConversationController {
    public interface CacheCallback { void onLoaded(List<TgMessage> messages); }

    public interface Listener {
        List<TgChat> chats();
        void setChats(List<TgChat> chats);
        List<TgMessage> messages();
        void setMessages(List<TgMessage> messages);
        void loadCachedMessages(long chatId, CacheCallback callback);
        void openTdChat(long chatId);
        void closeTdChat(long chatId);
        void setSearchResults(List<TgMessage> messages);
        TgMessage mapMessage(TdApi.Message message, long readMarker);
        void enqueueViewedMessages(long chatId, long[] messageIds);
        default void onOperationError(String message) { }
    }

    private final TdChatSessionController session;
    private final TdChatHistoryController history;
    private final Listener listener;

    public TdChatConversationController(TdChatSessionController session,
                                        TdChatHistoryController history,
                                        Listener listener) {
        this.session = session;
        this.history = history;
        this.listener = listener;
    }

    public void openChat(long chatId) {
        Long previousChatId = session.getActiveChat();
        if (previousChatId != null && previousChatId != chatId)
            history.closeChat(previousChatId, new TdChatHistoryController.Callback() {
                @Override public void onResult(TdApi.Object result) { }
                @Override public void onError(TdApi.Error error) { }
            });
        final int generation = session.open(chatId);
        listener.setSearchResults(new ArrayList<>());
        listener.setMessages(new ArrayList<>());
        listener.loadCachedMessages(chatId, cached -> {
            if (!isCurrent(chatId, generation) || cached == null || cached.isEmpty()) return;
            // Merge disk history even when the network's first page arrived first.
            // Otherwise a fast TDLib response could hide older messages already cached locally.
            Map<Long,TgMessage> merged = new LinkedHashMap<>();
            for (TgMessage item : cached) merged.put(item.getId(), item);
            for (TgMessage item : listener.messages()) merged.put(item.getId(), item);
            List<TgMessage> restored = new ArrayList<>(merged.values());
            restored.sort(TgMessageOrder.CHRONOLOGICAL);
            if (isCurrent(chatId, generation)) listener.setMessages(restored);
        });

        history.loadChat(chatId, new TdChatHistoryController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!isCurrent(chatId, generation)) return;
                if (!(result instanceof TdApi.Chat)) {
                    listener.onOperationError("Не удалось открыть чат: Telegram вернул некорректный ответ");
                    return;
                }
                TdApi.Chat chat = (TdApi.Chat) result;
                List<TgChat> updatedChats = new ArrayList<>();
                for (TgChat item : listener.chats()) updatedChats.add(item.getId() == chatId
                        ? copyChatReadState(item, chat.lastReadOutboxMessageId, chat.unreadCount) : item);
                listener.setChats(updatedChats);
                List<TgMessage> updatedMessages = new ArrayList<>();
                for (TgMessage item : listener.messages()) updatedMessages.add(item.getOutgoing()
                        ? copyMessage(item, item.getId() <= chat.lastReadOutboxMessageId, item.getReplyToText())
                        : item);
                listener.setMessages(updatedMessages);
            }
            @Override public void onError(TdApi.Error error) {
                if (isCurrent(chatId, generation))
                    listener.onOperationError(error == null ? "Не удалось загрузить чат"
                            : "Не удалось загрузить чат: " + error.message);
            }
        });

        // OpenChat is part of TDLib's foreground-chat lifecycle. It makes the active
        // conversation explicit before we ask TDLib for its newest history page.
        history.openChat(chatId, new TdChatHistoryController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (isCurrent(chatId, generation)) loadInitialHistory(chatId, generation, 0);
            }
            @Override public void onError(TdApi.Error error) {
                // History retrieval is still attempted: OpenChat can fail transiently
                // while the local database remains readable.
                if (isCurrent(chatId, generation)) loadInitialHistory(chatId, generation, 0);
            }
        });

    }

    private void loadInitialHistory(long chatId,int generation,int attempt){
        history.loadInitial(chatId,new TdChatHistoryController.Callback(){
            @Override public void onResult(TdApi.Object result){
                if(!isCurrent(chatId,generation))return;
                if(!(result instanceof TdApi.Messages)){
                    listener.onOperationError("Не удалось загрузить историю переписки");
                    return;
                }
                TdApi.Message[] loaded=((TdApi.Messages)result).messages;
                // TDLib can briefly return an empty first page while the chat is being opened.
                // Retry once automatically so the user never has to leave and re-enter the chat.
                if(loaded.length==0 && attempt<5){
                    long[] retryDelays={350L,700L,1400L,2400L,4000L};
                    new Handler(Looper.getMainLooper()).postDelayed(
                            ()->{if(isCurrent(chatId,generation))loadInitialHistory(chatId,generation,attempt+1);},
                            retryDelays[attempt]);
                    return;
                }
                // TDLib may return fewer than the requested 50 messages even when
                // older history still exists. Only an actually empty page proves exhaustion.
                long readMarker=readMarker(chatId);
                List<TgMessage> mapped=new ArrayList<>(loaded.length);
                for(TdApi.Message message:loaded)mapped.add(listener.mapMessage(message,readMarker));
                Map<Long,TgMessage> byId=new LinkedHashMap<>();
                for(TgMessage item:mapped)byId.put(item.getId(),item);
                for(TgMessage item:listener.messages())byId.put(item.getId(),item);
                List<TgMessage> combined=new ArrayList<>(byId.values());
                Map<Long,TgMessage> allById=indexById(combined);
                List<TgMessage> resolved=new ArrayList<>(combined.size());
                for(TgMessage item:combined){
                    String reply=item.getReplyToMessageId()==0L?item.getReplyToText()
                            :textFor(allById,item.getReplyToMessageId(),item.getReplyToText());
                    resolved.add(copyMessage(item,item.isRead(),reply));
                }
                resolved.sort(TgMessageOrder.CHRONOLOGICAL);
                listener.setMessages(resolved);
                // Warm the recent history window in the background so opening a chat
                // shows more than the first TDLib page. Keep the in-memory window bounded;
                // older pages remain available through normal scroll pagination.
                if(resolved.size()<500)loadOlderMessages(chatId);
                List<Long> incoming=new ArrayList<>();
                for(TdApi.Message message:loaded)if(!message.isOutgoing)incoming.add(message.id);
                if(!incoming.isEmpty()){
                    long[] ids=new long[incoming.size()];
                    for(int i=0;i<incoming.size();i++)ids[i]=incoming.get(i);
                    listener.enqueueViewedMessages(chatId,ids);
                }
            }
            @Override public void onError(TdApi.Error error){
                if(isCurrent(chatId,generation))
                    listener.onOperationError(error==null?"Не удалось загрузить историю переписки"
                            :"Не удалось загрузить историю: "+error.message);
            }
        });
    }

    public void closeChat() {
        Long closingChatId = session.getActiveChat();
        session.close();
        listener.setSearchResults(new ArrayList<>());
        if (closingChatId != null) history.closeChat(closingChatId,
                new TdChatHistoryController.Callback() {
                    @Override public void onResult(TdApi.Object result) { }
                    @Override public void onError(TdApi.Error error) { }
                });
    }

    public void searchChatMessages(long chatId, String query) {
        String value = query == null ? "" : query.trim();
        int generation = session.nextSearchGeneration();
        if (value.isEmpty()) {
            listener.setSearchResults(new ArrayList<>());
            return;
        }
        if (!isActive(chatId)) return;
        listener.setSearchResults(new ArrayList<>());
        history.search(chatId, value, new TdChatHistoryController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (generation != session.getSearchGeneration() || !isActive(chatId)) return;
                if (!(result instanceof TdApi.FoundChatMessages)) {
                    listener.onOperationError("Telegram вернул некорректный результат поиска");
                    return;
                }
                TdApi.Message[] found = ((TdApi.FoundChatMessages) result).messages;
                long readMarker = readMarker(chatId);
                List<TgMessage> mapped = new ArrayList<>(found.length);
                for (TdApi.Message message : found) mapped.add(listener.mapMessage(message, readMarker));
                mapped.sort(TgMessageOrder.CHRONOLOGICAL);
                listener.setSearchResults(mapped);
            }
            @Override public void onError(TdApi.Error error) {
                if (generation == session.getSearchGeneration() && isActive(chatId))
                    listener.onOperationError(error == null ? "Не удалось выполнить поиск по переписке"
                            : "Ошибка поиска: " + error.message);
            }
        });
    }

    public interface ProfileSectionCallback { void onResult(List<TgMessage> messages,long nextFromMessageId); }

    public void searchProfileSection(long chatId,String tab,ProfileSectionCallback callback) {
        searchProfileSection(chatId,tab,0L,callback);
    }

    public void searchProfileSection(long chatId,String tab,long fromMessageId,ProfileSectionCallback callback) {
        if(callback==null)return;
        if(!isActive(chatId)){
            // Always finish the UI request; otherwise the profile tab can stay
            // in its loading state forever when opened outside the active chat.
            callback.onResult(new ArrayList<>(),0L);
            return;
        }
        final int generation=session.getSessionGeneration();
        history.searchProfileSection(chatId,tab,fromMessageId,new TdChatHistoryController.Callback(){
            @Override public void onResult(TdApi.Object result){
                if(!isCurrent(chatId,generation))return;
                if(!(result instanceof TdApi.FoundChatMessages)){
                    // Profile media tabs are optional; keep the chat and profile usable.
                    callback.onResult(null,0L);
                    return;
                }
                TdApi.FoundChatMessages page=(TdApi.FoundChatMessages)result;
                TdApi.Message[] found=page.messages;
                long marker=readMarker(chatId);
                List<TgMessage> mapped=new ArrayList<>(found.length);
                for(TdApi.Message message:found)mapped.add(listener.mapMessage(message,marker));
                mapped.sort((a,b)->Integer.compare(b.getDate(),a.getDate()));
                callback.onResult(mapped,page.nextFromMessageId);
            }
            @Override public void onError(TdApi.Error error){
                if(isCurrent(chatId,generation)){
                    // A missing media section must not be surfaced as a global connection failure.
                    callback.onResult(null,0L);
                }
            }
        });
    }

    public void loadOlderMessages(long chatId) {
        if (!isActive(chatId) || session.isLoading(chatId) || session.isExhausted(chatId)) return;
        List<TgMessage> previous = listener.messages();
        if (previous.isEmpty()) return;
        // Locally pending messages may have synthetic negative IDs. TDLib only accepts
        // a real message ID as the pagination cursor, so select the oldest positive ID.
        long oldestMessageId = Long.MAX_VALUE;
        for (TgMessage item : previous) {
            if (item != null && item.getId() > 0L && item.getId() < oldestMessageId)
                oldestMessageId = item.getId();
        }
        if (oldestMessageId == Long.MAX_VALUE) return;
        final int generation = session.getSessionGeneration();
        session.markLoading(chatId, generation);
        history.loadOlder(chatId, oldestMessageId, new TdChatHistoryController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                session.clearLoading(chatId, generation);
                if (session.getSessionGeneration() != generation) return;
                if (!isActive(chatId)) return;
                if (!(result instanceof TdApi.Messages)) {
                    listener.onOperationError("Telegram вернул некорректную историю сообщений");
                    return;
                }
                TdApi.Message[] loaded = ((TdApi.Messages) result).messages;
                if (loaded.length == 0) {
                    session.markExhausted(chatId);
                    return;
                }

                List<TgMessage> current = listener.messages();
                long readMarker = readMarker(chatId);
                List<TgMessage> combined = new ArrayList<>();
                for (TdApi.Message message : loaded) combined.add(listener.mapMessage(message, readMarker));
                combined.addAll(current);
                Map<Long, TgMessage> unique = new LinkedHashMap<>();
                // Prefer the already-rendered copy when a pagination page overlaps the active window;
                // it may contain newer animated text, read state, reactions, or media metadata.
                for (TgMessage item : combined) unique.put(item.getId(), item);
                combined = new ArrayList<>(unique.values());
                combined.sort(TgMessageOrder.CHRONOLOGICAL);
                Map<Long, TgMessage> byId = indexById(combined);
                List<TgMessage> resolved = new ArrayList<>(combined.size());
                for (TgMessage item : combined) {
                    String reply = item.getReplyToMessageId() != 0L && item.getReplyToText().trim().isEmpty()
                            ? textFor(byId, item.getReplyToMessageId(), item.getReplyToText())
                            : item.getReplyToText();
                    resolved.add(copyMessage(item, item.isRead(), reply));
                }
                listener.setMessages(resolved);
                // A short page is not an end-of-history signal: TDLib chooses its
                // optimal page size. Stop only when the page contributed no new messages.
                if (resolved.size() == current.size()) {
                    session.markExhausted(chatId);
                } else if (resolved.size() < 500) {
                    // Continue warming the recent history without waiting for a manual
                    // scroll to the very top. The bounded window avoids unbounded memory
                    // growth in large group/channel histories.
                    loadOlderMessages(chatId);
                }
            }
            @Override public void onError(TdApi.Error error) {
                session.clearLoading(chatId, generation);
                if (isCurrent(chatId, generation))
                    listener.onOperationError(error == null ? "Не удалось загрузить предыдущие сообщения"
                            : "Не удалось загрузить предыдущие сообщения: " + error.message);
            }
        });
    }

    private long readMarker(long chatId) {
        for (TgChat chat : listener.chats()) if (chat.getId() == chatId)
            return chat.getLastReadOutboxMessageId();
        return 0L;
    }

    private boolean isCurrent(long chatId, int generation) {
        return isActive(chatId) && session.getSessionGeneration() == generation;
    }

    private boolean isActive(long chatId) {
        Long active = session.getActiveChat();
        return active != null && active == chatId;
    }

    private static Map<Long, TgMessage> indexById(List<TgMessage> messages) {
        Map<Long, TgMessage> result = new LinkedHashMap<>();
        for (TgMessage message : messages) result.put(message.getId(), message);
        return result;
    }

    private static String textFor(Map<Long, TgMessage> messages, long id, String fallback) {
        TgMessage reply = messages.get(id);
        return reply == null ? fallback : reply.getText();
    }

    private static TgChat copyChatReadState(TgChat chat, long readMarker, int unreadCount) {
        return new TgChat(chat.getId(), chat.getTitle(), chat.getPreview(), chat.getLastDate(),
                unreadCount, chat.getAvatarPath(), chat.getKind(), chat.getArchived(), chat.getStatus(),
                chat.isOnline(), chat.isPremium(), readMarker, chat.getHasStory(), chat.getHasUnviewedStory(),
                chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted(), chat.getPinnedOrder());
    }

    private static TgMessage copyMessage(TgMessage message, boolean read, String replyText) {
        return new TgMessage(message.getId(), message.getText(), message.getOutgoing(), message.getDate(),
                read, message.getVideoShape(), message.getVideoPath(), message.getReplyToMessageId(),
                replyText, message.getReactions(), message.getPhotoPath(), message.getMediaKind(),
                message.getMediaPath(), message.getMediaName(), message.getMediaMimeType(),
                message.getMediaDuration(), message.getMediaSize(), message.isPinned(),
                message.getMediaWaveform()).withSenderId(message.getSenderId());
    }
}
