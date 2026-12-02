package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.List;

/** TDLib-backed GIF search, saved animations and inline-result sending. */
public final class TdGifController {
    public interface Requester {
        void send(TdApi.Function<?> function, TdStickerController.Callback callback);
    }

    private static final String SEARCH_BOT_OPTION = "animation_search_bot_username";
    private final Requester requester;
    private long animationBotUserId;
    private boolean resolvingBot;
    private final List<SearchRequest> pendingSearches = new ArrayList<>();

    private static final class SearchRequest {
        final long chatId;
        final String query;
        final String offset;
        final TdStickerController.Callback callback;
        SearchRequest(long chatId, String query, String offset,
                      TdStickerController.Callback callback) {
            this.chatId = chatId;
            this.query = query;
            this.offset = offset == null ? "" : offset;
            this.callback = callback;
        }
    }

    public TdGifController(Requester requester) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
    }

    public void loadSaved(TdStickerController.Callback callback) {
        request(new TdApi.GetSavedAnimations(), callback);
    }

    public void search(long chatId, String query, TdStickerController.Callback callback) {
        search(chatId, query, "", callback);
    }

    public void search(long chatId, String query, String offset,
                       TdStickerController.Callback callback) {
        if (chatId <= 0L) {
            fail(callback, 400, "Не выбран чат для поиска GIF");
            return;
        }
        SearchRequest item = new SearchRequest(chatId,
                query == null ? "" : query.trim(), offset, callback);
        synchronized (pendingSearches) {
            if (animationBotUserId > 0L) {
                searchResolved(item, animationBotUserId);
                return;
            }
            pendingSearches.add(item);
            if (resolvingBot) return;
            resolvingBot = true;
        }
        resolveAnimationBot();
    }

    private void resolveAnimationBot() {
        TdApi.GetOption option = new TdApi.GetOption();
        option.name = SEARCH_BOT_OPTION;
        request(option, new TdStickerController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                String username = result instanceof TdApi.OptionValueString
                        ? ((TdApi.OptionValueString) result).value : "";
                username = username == null ? "" : username.trim().replaceFirst("^@", "");
                if (username.isEmpty()) {
                    finishBotResolution(0L, new TdApi.Error(404,
                            "Telegram не настроил встроенный поиск GIF для этого клиента"));
                    return;
                }
                resolveBotChat(username);
            }
            @Override public void onError(TdApi.Error error) {
                finishBotResolution(0L, error);
            }
        });
    }

    private void resolveBotChat(String username) {
        TdApi.SearchPublicChat search = new TdApi.SearchPublicChat();
        search.username = username;
        request(search, new TdStickerController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                long userId = 0L;
                if (result instanceof TdApi.Chat) {
                    TdApi.Chat chat = (TdApi.Chat) result;
                    if (chat.type instanceof TdApi.ChatTypePrivate)
                        userId = ((TdApi.ChatTypePrivate) chat.type).userId;
                }
                finishBotResolution(userId, null);
            }
            @Override public void onError(TdApi.Error error) {
                finishBotResolution(0L, error);
            }
        });
    }

    private void finishBotResolution(long userId, TdApi.Error error) {
        List<SearchRequest> queued;
        synchronized (pendingSearches) {
            animationBotUserId = userId;
            resolvingBot = false;
            queued = new ArrayList<>(pendingSearches);
            pendingSearches.clear();
        }
        if (userId <= 0L) {
            String message = error == null || error.message == null
                    ? "Telegram не предоставил каталог GIF" : error.message;
            for (SearchRequest item : queued) fail(item.callback, 404, message);
            return;
        }
        for (SearchRequest item : queued) searchResolved(item, userId);
    }

    private void searchResolved(SearchRequest item, long botUserId) {
        TdApi.GetInlineQueryResults query = new TdApi.GetInlineQueryResults();
        query.botUserId = botUserId;
        query.chatId = item.chatId;
        query.userLocation = null;
        query.query = item.query;
        query.offset = item.offset;
        request(query, item.callback);
    }

    public void sendInline(long chatId, long queryId, String resultId,
                           TdStickerController.Callback callback) {
        if (chatId <= 0L || queryId <= 0L || resultId == null || resultId.isEmpty()) {
            fail(callback, 400, "Некорректный GIF для отправки");
            return;
        }
        TdApi.SendInlineQueryResultMessage send = new TdApi.SendInlineQueryResultMessage();
        send.chatId = chatId;
        send.messageThreadId = 0L;
        send.replyTo = null;
        send.options = null;
        send.queryId = queryId;
        send.resultId = resultId;
        send.hideViaBot = true;
        request(send, callback);
    }

    public void saveAnimation(int fileId, TdStickerController.Callback callback) {
        if (fileId <= 0) {
            fail(callback, 400, "Файл GIF недоступен для сохранения");
            return;
        }
        request(new TdApi.AddSavedAnimation(new TdApi.InputFileId(fileId)), callback);
    }

    public void removeSavedAnimation(int fileId, TdStickerController.Callback callback) {
        if (fileId <= 0) {
            fail(callback, 400, "Файл GIF недоступен для удаления");
            return;
        }
        request(new TdApi.RemoveSavedAnimation(new TdApi.InputFileId(fileId)), callback);
    }

    public void downloadFile(int fileId, TdStickerController.Callback callback) {
        if (fileId <= 0) {
            fail(callback, 400, "Файл GIF недоступен");
            return;
        }
        request(new TdApi.DownloadFile(fileId, 32, 0L, 0L, true), callback);
    }

    private void request(TdApi.Function<?> function, TdStickerController.Callback callback) {
        try {
            requester.send(function, callback);
        } catch (RuntimeException error) {
            fail(callback, 500, error.getMessage() == null
                    ? "Не удалось выполнить запрос GIF" : error.getMessage());
        }
    }

    private static void fail(TdStickerController.Callback callback, int code, String message) {
        if (callback != null) callback.onError(new TdApi.Error(code, message));
    }
}
