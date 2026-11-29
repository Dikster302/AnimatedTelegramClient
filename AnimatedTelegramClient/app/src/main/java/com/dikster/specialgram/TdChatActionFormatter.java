package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Converts TDLib chat activity updates into concise Russian UI labels. */
public final class TdChatActionFormatter {
    private TdChatActionFormatter() { }

    public static String format(TdApi.ChatAction action) {
        if (action == null || action instanceof TdApi.ChatActionCancel) return "";
        if (action instanceof TdApi.ChatActionTyping) return "печатает…";
        if (action instanceof TdApi.ChatActionRecordingVoiceNote) return "записывает голосовое сообщение…";
        if (action instanceof TdApi.ChatActionUploadingVoiceNote) return "отправляет голосовое сообщение…";
        if (action instanceof TdApi.ChatActionRecordingVideoNote) return "записывает видеосообщение…";
        if (action instanceof TdApi.ChatActionUploadingVideoNote) return "отправляет видеосообщение…";
        if (action instanceof TdApi.ChatActionRecordingVideo) return "записывает видео…";
        if (action instanceof TdApi.ChatActionUploadingVideo) return "отправляет видео…";
        if (action instanceof TdApi.ChatActionUploadingPhoto) return "отправляет фото…";
        if (action instanceof TdApi.ChatActionUploadingDocument) return "отправляет файл…";
        if (action instanceof TdApi.ChatActionChoosingSticker) return "выбирает стикер…";
        if (action instanceof TdApi.ChatActionChoosingLocation) return "выбирает геопозицию…";
        return "";
    }
}
