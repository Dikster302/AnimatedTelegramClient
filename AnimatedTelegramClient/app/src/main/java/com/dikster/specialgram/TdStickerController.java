package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** TDLib-backed sticker catalog, set management, favorites, recents and sending. */
public final class TdStickerController {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }

    private final Requester requester;

    public TdStickerController(Requester requester) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
    }

    public void loadInstalled(Callback callback) {
        request(new TdApi.GetInstalledStickerSets(new TdApi.StickerTypeRegular()), callback);
    }

    public void loadTrending(Callback callback) {
        request(new TdApi.GetTrendingStickerSets(new TdApi.StickerTypeRegular(), 0, 30), callback);
    }

    public void searchSets(String query, Callback callback) {
        String value = query == null ? "" : query.trim();
        if (value.isEmpty()) loadInstalled(callback);
        else request(new TdApi.SearchStickerSets(new TdApi.StickerTypeRegular(), value), callback);
    }

    public void loadSet(long setId, Callback callback) {
        if (setId <= 0L) {
            fail(callback, 400, "Некорректный идентификатор набора");
            return;
        }
        request(new TdApi.GetStickerSet(setId), callback);
    }

    public void searchSetByName(String name, Callback callback) {
        String value = name == null ? "" : name.trim().replaceFirst("^@", "");
        if (value.isEmpty()) {
            fail(callback, 400, "Укажите имя набора стикеров");
            return;
        }
        request(new TdApi.SearchStickerSet(value, false), callback);
    }

    public void searchStickers(long chatId, String query, Callback callback) {
        String value = query == null ? "" : query.trim();
        request(new TdApi.GetStickers(new TdApi.StickerTypeRegular(), value, 100, chatId), callback);
    }

    public void loadRecent(Callback callback) {
        request(new TdApi.GetRecentStickers(false), callback);
    }

    public void loadFavorites(Callback callback) {
        request(new TdApi.GetFavoriteStickers(), callback);
    }

    public void installSet(long setId, boolean install, Callback callback) {
        if (setId <= 0L) {
            fail(callback, 400, "Некорректный идентификатор набора");
            return;
        }
        request(new TdApi.ChangeStickerSet(setId, install, false), callback);
    }

    public void downloadSticker(int fileId, Callback callback) {
        if (fileId <= 0) {
            fail(callback, 400, "Некорректный файл стикера");
            return;
        }
        request(new TdApi.DownloadFile(fileId, 32, 0L, 0L, true), callback);
    }

    public void setFavorite(int fileId, boolean favorite, Callback callback) {
        if (fileId <= 0) {
            fail(callback, 400, "Некорректный файл стикера");
            return;
        }
        TdApi.InputFile input = new TdApi.InputFileId(fileId);
        request(favorite ? new TdApi.AddFavoriteSticker(input)
                : new TdApi.RemoveFavoriteSticker(input), callback);
    }

    public void send(long chatId, TdApi.Sticker sticker, Callback callback) {
        if (chatId <= 0L || sticker == null || sticker.sticker == null
                || sticker.sticker.id <= 0) {
            fail(callback, 400, "Некорректный стикер или чат");
            return;
        }
        TdApi.InputSticker inputSticker = new TdApi.InputSticker();
        inputSticker.sticker = new TdApi.InputFileId(sticker.sticker.id);
        inputSticker.thumbnail = null;
        inputSticker.width = Math.max(1, sticker.width);
        inputSticker.height = Math.max(1, sticker.height);
        TdApi.InputMessageSticker content = new TdApi.InputMessageSticker();
        content.sticker = inputSticker;
        content.emoji = sticker.emoji == null || sticker.emoji.isEmpty() ? "🙂" : sticker.emoji;
        request(new TdApi.SendMessage(chatId, null, null, null, null, content), new Callback() {
            @Override public void onResult(TdApi.Object result) {
                request(new TdApi.AddRecentSticker(false,
                        new TdApi.InputFileId(sticker.sticker.id)), null);
                if (callback != null) callback.onResult(result);
            }
            @Override public void onError(TdApi.Error error) {
                if (callback != null) callback.onError(error);
            }
        });
    }

    private void request(TdApi.Function<?> function, Callback callback) {
        try {
            requester.send(function, callback);
        } catch (RuntimeException error) {
            fail(callback, 500, error.getMessage() == null
                    ? "Не удалось выполнить операцию со стикерами" : error.getMessage());
        }
    }

    private static void fail(Callback callback, int code, String message) {
        if (callback != null) callback.onError(new TdApi.Error(code, message));
    }
}
