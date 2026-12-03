package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Java implementation of message, media and history commands. */
public final class TdMessageActionsController {
    public interface Callback {
        void onResult(TdApi.Object result);
        void onError(TdApi.Error error);
    }
    public interface Requester {
        void send(TdApi.Function<?> function, Callback callback);
    }
    public interface Listener {
        void onMessageDeleted(long chatId, long messageId);
        void onHistoryCleared(long chatId);
        void onOperationError(String message);
    }

    private final Requester requester;
    private final Listener listener;

    public TdMessageActionsController(Requester requester, Listener listener) {
        if (requester == null) throw new IllegalArgumentException("requester == null");
        this.requester = requester;
        this.listener = listener;
    }

    public void sendPhoto(long chatId, String path, String caption) {
        if (!isReadableMedia(chatId, path, 20L * 1024L * 1024L)) return;
        TdApi.InputPhoto photo = new TdApi.InputPhoto();
        photo.photo = new TdApi.InputFileLocal(path);
        photo.thumbnail = null;
        photo.video = null;
        photo.addedStickerFileIds = new int[0];
        photo.width = 0;
        photo.height = 0;
        TdApi.InputMessagePhoto content = new TdApi.InputMessagePhoto();
        content.photo = photo;
        content.caption = new TdApi.FormattedText(caption, null);
        sendMessage(chatId, content);
    }

    public void sendSticker(long chatId, String path) {
        if (!isReadableMedia(chatId, path, 5L * 1024L * 1024L)) return;
        if (!path.toLowerCase(java.util.Locale.US).endsWith(".webp")) {
            reportError(new TdApi.Error(400, "Стикер должен быть в формате WebP"));
            return;
        }
        try {
            MediaPreparation.validateStaticWebpSticker(new java.io.File(path));
        } catch (Exception invalid) {
            reportError(new TdApi.Error(400, invalid.getMessage() == null
                    ? "Некорректный WebP-стикер" : invalid.getMessage()));
            return;
        }
        android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(path, bounds);
        TdApi.InputSticker inputSticker = new TdApi.InputSticker();
        inputSticker.sticker = new TdApi.InputFileLocal(path);
        inputSticker.thumbnail = null;
        inputSticker.width = bounds.outWidth;
        inputSticker.height = bounds.outHeight;
        TdApi.InputMessageSticker sticker = new TdApi.InputMessageSticker();
        sticker.sticker = inputSticker;
        sticker.emoji = "🙂";
        safeSend(new TdApi.SendMessage(chatId, null, null, null, null, sticker),
                new Callback() {
                    @Override public void onResult(TdApi.Object result) {
                        safeSend(new TdApi.AddRecentSticker(false,
                                new TdApi.InputFileLocal(path)), null);
                    }
                    @Override public void onError(TdApi.Error error) { reportError(error); }
                });
    }

    public void sendAnimation(long chatId,String path,String caption){
        if(chatId<=0L||path==null||path.trim().isEmpty()||!new java.io.File(path).isFile()
                ||!path.toLowerCase(java.util.Locale.US).endsWith(".gif")){
            reportError(new TdApi.Error(400,"Выберите корректный GIF-файл"));return;
        }
        java.io.File file=new java.io.File(path);
        if(file.length()<=0L||file.length()>20L*1024L*1024L){
            reportError(new TdApi.Error(400,"Размер GIF должен быть от 1 байта до 20 МБ"));return;
        }
        android.graphics.Movie movie=android.graphics.Movie.decodeFile(path);
        if(movie==null||movie.width()<=0||movie.height()<=0
                ||movie.width()>4096||movie.height()>4096){
            reportError(new TdApi.Error(400,"Не удалось прочитать GIF или изображение слишком большое"));return;
        }
        int durationMs=movie.duration();
        int durationSeconds=durationMs<=0?1:Math.max(1,(durationMs+999)/1000);
        TdApi.InputAnimation inputAnimation=new TdApi.InputAnimation();
        inputAnimation.animation=new TdApi.InputFileLocal(path);
        inputAnimation.thumbnail=null;
        inputAnimation.addedStickerFileIds=new int[0];
        inputAnimation.duration=durationSeconds;
        inputAnimation.width=movie.width();
        inputAnimation.height=movie.height();
        TdApi.InputMessageAnimation animation=new TdApi.InputMessageAnimation();
        animation.animation=inputAnimation;
        animation.caption=new TdApi.FormattedText(caption==null?"":caption,null);
        animation.showCaptionAboveMedia=false;
        animation.hasSpoiler=false;
        sendMessage(chatId,animation);
    }

    public void sendDocument(long chatId, String path, String caption) {
        if (!isReadableMedia(chatId, path, 50L * 1024L * 1024L)) return;
        TdApi.InputDocument document = new TdApi.InputDocument();
        document.document = new TdApi.InputFileLocal(path);
        document.thumbnail = null;
        document.disableContentTypeDetection = false;
        TdApi.InputMessageDocument content = new TdApi.InputMessageDocument();
        content.document = document;
        content.caption = new TdApi.FormattedText(caption, null);
        sendMessage(chatId, content);
    }

    public void sendVideo(long chatId, String path, String shape) {
        if (chatId <= 0 || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) {
            reportError(new TdApi.Error(400, "Видеофайл не найден или параметры отправки некорректны"));
            return;
        }
        android.media.MediaExtractor extractor = new android.media.MediaExtractor();
        int durationSeconds = 0, width = 0, height = 0;
        try {
            extractor.setDataSource(path);
            android.media.MediaFormat videoFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                android.media.MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(android.media.MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    videoFormat = candidate;
                    break;
                }
            }
            if (videoFormat == null || !"video/avc".equals(
                    videoFormat.getString(android.media.MediaFormat.KEY_MIME))
                    || !videoFormat.containsKey(android.media.MediaFormat.KEY_DURATION)) {
                reportError(new TdApi.Error(400, "Для отправки видео требуется MP4 с кодеком H.264"));
                return;
            }
            long durationUs = videoFormat.getLong(android.media.MediaFormat.KEY_DURATION);
            if (durationUs <= 0L || durationUs > 60_000_000L) {
                reportError(new TdApi.Error(400, "Длительность видео должна быть от 1 до 60 секунд"));
                return;
            }
            durationSeconds = (int) Math.max(1L, (durationUs + 999_999L) / 1_000_000L);
            width = videoFormat.getInteger(android.media.MediaFormat.KEY_WIDTH);
            height = videoFormat.getInteger(android.media.MediaFormat.KEY_HEIGHT);
            int rotation = videoFormat.containsKey(android.media.MediaFormat.KEY_ROTATION)
                    ? videoFormat.getInteger(android.media.MediaFormat.KEY_ROTATION) : 0;
            if (rotation == 90 || rotation == 270) {
                int swap = width; width = height; height = swap;
            }
            if (width <= 0 || height <= 0) {
                reportError(new TdApi.Error(400, "Не удалось определить разрешение видео"));
                return;
            }
        } catch (Exception failure) {
            reportError(new TdApi.Error(400, "Не удалось прочитать видеофайл: "
                    + (failure.getMessage() == null ? "ошибка формата" : failure.getMessage())));
            return;
        } finally {
            extractor.release();
        }
        TdApi.InputVideo video = new TdApi.InputVideo();
        video.video = new TdApi.InputFileLocal(path);
        video.thumbnail = null;
        video.addedStickerFileIds = new int[0];
        video.duration = durationSeconds;
        video.width = width;
        video.height = height;
        video.supportsStreaming = true;
        TdApi.InputMessageVideo content = new TdApi.InputMessageVideo();
        content.video = video;
        // A gallery-selected video is a regular Telegram video, never a video note.
        // Keep the video-note shape preference out of its caption so the mapper
        // cannot mistake an ordinary attachment for a custom circular video.
        content.caption = null;
        sendMessage(chatId, content);
    }

    public void sendVideoNote(long chatId,String path,int durationSeconds,int length,String shape) {
        if(chatId<=0||path==null||path.trim().isEmpty()||!new java.io.File(path).isFile()
                ||durationSeconds<1||durationSeconds>60||length<=0||length>640) {
            reportError(new TdApi.Error(400,"Некорректные параметры видеокружка"));
            return;
        }
        TdMessageMapper.rememberLocalVideoNoteShape(path,shape);
        TdApi.InputVideoNote videoNote=new TdApi.InputVideoNote();
        videoNote.videoNote=new TdApi.InputFileLocal(path);
        videoNote.thumbnail=null;
        videoNote.duration=durationSeconds;
        videoNote.length=length;
        TdApi.InputMessageVideoNote content=new TdApi.InputMessageVideoNote();
        content.videoNote=videoNote;
        content.selfDestructType=null;
        sendMessage(chatId,content);
    }

    public void sendVoiceNote(long chatId,String path,int durationSeconds,byte[] waveform) {
        if(chatId<=0L||path==null||path.trim().isEmpty()||!new java.io.File(path).isFile()
                ||!path.toLowerCase(java.util.Locale.US).endsWith(".ogg")
                ||durationSeconds<1||durationSeconds>300) {
            reportError(new TdApi.Error(400,"Голосовое сообщение должно быть корректным файлом OGG/Opus длительностью от 1 до 300 секунд"));
            return;
        }
        TdApi.InputVoiceNote inputVoiceNote=new TdApi.InputVoiceNote();
        inputVoiceNote.voiceNote=new TdApi.InputFileLocal(path);
        inputVoiceNote.duration=durationSeconds;
        inputVoiceNote.waveform=waveform==null?new byte[0]:waveform;
        TdApi.InputMessageVoiceNote voice=new TdApi.InputMessageVoiceNote();
        voice.voiceNote=inputVoiceNote;
        voice.caption=new TdApi.FormattedText("",null);
        voice.selfDestructType=null;
        sendMessage(chatId,voice);
    }

    public void sendAudioFile(long chatId,String path,int durationSeconds){
        String lower=path==null?"":path.toLowerCase(java.util.Locale.US);
        boolean supported=lower.endsWith(".m4a")||lower.endsWith(".mp3");
        if(chatId<=0L||path==null||path.trim().isEmpty()||!new java.io.File(path).isFile()
                ||!supported||durationSeconds<1||durationSeconds>86400){
            reportError(new TdApi.Error(400,"Для музыкального сообщения нужен файл MP3 или M4A с корректной длительностью"));
            return;
        }
        android.media.MediaMetadataRetriever metadata=new android.media.MediaMetadataRetriever();
        String title=null,performer=null;
        try{
            metadata.setDataSource(path);
            title=metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE);
            performer=metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST);
        }catch(Exception ignored){
        }finally{try{metadata.release();}catch(Exception ignored){}}
        TdApi.InputAudio inputAudio=new TdApi.InputAudio();
        inputAudio.audio=new TdApi.InputFileLocal(path);
        inputAudio.albumCoverThumbnail=null;
        inputAudio.duration=durationSeconds;
        inputAudio.title=title==null||title.trim().isEmpty()?new java.io.File(path).getName():title;
        inputAudio.performer=performer==null?"":performer;
        TdApi.InputMessageAudio content=new TdApi.InputMessageAudio();
        content.audio=inputAudio;
        content.caption=new TdApi.FormattedText("",null);
        sendMessage(chatId,content);
    }

    public void sendLocation(long chatId,double latitude,double longitude,float accuracy){
        if(chatId<=0L||!Double.isFinite(latitude)||!Double.isFinite(longitude)
                ||latitude < -90d||latitude > 90d||longitude < -180d||longitude > 180d
                ||!Float.isFinite(accuracy)||accuracy<0f||accuracy>10000f){
            reportError(new TdApi.Error(400,"Некорректные координаты геопозиции"));return;
        }
        TdApi.Location location=new TdApi.Location(latitude,longitude,accuracy);
        sendMessage(chatId,new TdApi.InputMessageLocation(location));
    }

    public void sendContact(long chatId,String phoneNumber,String firstName,String lastName){
        String phone=phoneNumber==null?"":phoneNumber.trim();
        String first=firstName==null?"":firstName.trim();
        String last=lastName==null?"":lastName.trim();
        if(chatId<=0L||phone.isEmpty()||(first.isEmpty()&&last.isEmpty())){
            reportError(new TdApi.Error(400,"Для отправки контакта нужны имя и номер телефона"));
            return;
        }
        TdApi.Contact contact=new TdApi.Contact();
        contact.phoneNumber=phone;
        contact.firstName=first;
        contact.lastName=last;
        contact.vcard="BEGIN:VCARD\r\nVERSION:3.0\r\nN:"+escapeVCard(last)+";"+escapeVCard(first)
                +";;;;\r\nFN:"+escapeVCard((first+" "+last).trim())
                +"\r\nTEL;TYPE=CELL:"+escapeVCard(phone)+"\r\nEND:VCARD";
        contact.userId=0L;
        TdApi.InputMessageContact content=new TdApi.InputMessageContact();
        content.contact=contact;
        sendMessage(chatId,content);
    }

    private static String escapeVCard(String value){
        if(value==null)return "";
        return value.replace("\\","\\\\").replace(";","\\;")
                .replace(",","\\,").replace("\r","").replace("\n","\\n");
    }

    public void sendText(long chatId, String text, Long replyToMessageId) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return;
        TdApi.InputMessageReplyTo reply = replyToMessageId == null ? null
                : new TdApi.InputMessageReplyToMessage(replyToMessageId, null, 0, null);
        TdApi.InputMessageText content = new TdApi.InputMessageText(
                new TdApi.FormattedText(value, null), null, true);
        safeSend(new TdApi.SendMessage(chatId, null, reply, null, null, content), actionCallback());
    }

    public void replyToStory(long chatId, int storyId, String text) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return;
        TdApi.InputMessageReplyTo reply = new TdApi.InputMessageReplyToStory(chatId, storyId);
        TdApi.InputMessageText content = new TdApi.InputMessageText(
                new TdApi.FormattedText(value, null), null, true);
        safeSend(new TdApi.SendMessage(chatId, null, reply, null, null, content), actionCallback());
    }

    public void react(long chatId, long messageId, String emoji, boolean alreadyChosen) {
        TdApi.Function<?> function = alreadyChosen
                ? new TdApi.RemoveMessageReaction(chatId, messageId, new TdApi.ReactionTypeEmoji(emoji))
                : new TdApi.AddMessageReaction(chatId, messageId, new TdApi.ReactionTypeEmoji(emoji), false, true);
        safeSend(function, actionCallback());
    }

    public void forward(long fromChatId, long toChatId, long messageId) {
        safeSend(new TdApi.ForwardMessages(toChatId, null, fromChatId,
                new long[]{messageId}, null, false, false), actionCallback());
    }

    public void pin(long chatId, long messageId, boolean pinned) {
        safeSend(pinned
                ? new TdApi.PinChatMessage(chatId, messageId, true, false)
                : new TdApi.UnpinChatMessage(chatId, messageId), actionCallback());
    }

    public void delete(long chatId, long messageId, boolean revoke) {
        safeSend(new TdApi.DeleteMessages(chatId, new long[]{messageId}, revoke),
                new Callback() {
                    @Override public void onResult(TdApi.Object result) {
                        if (result instanceof TdApi.Ok) listener.onMessageDeleted(chatId, messageId);
                    }
                    @Override public void onError(TdApi.Error error) { reportError(error); }
                });
    }

    public void clearHistory(long chatId, boolean revoke) {
        safeSend(new TdApi.DeleteChatHistory(chatId, false, revoke), new Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (result instanceof TdApi.Ok) listener.onHistoryCleared(chatId);
            }
            @Override public void onError(TdApi.Error error) { reportError(error); }
        });
    }

    public void editText(long chatId, long messageId, String text) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return;
        TdApi.InputMessageText content = new TdApi.InputMessageText(
                new TdApi.FormattedText(value, null), null, true);
        safeSend(new TdApi.EditMessageText(chatId, messageId, null, content), actionCallback());
    }

    /** Edits a media caption while retaining Specialgram's invisible video-shape marker. */
    public void editCaption(long chatId,long messageId,String text){
        editCaption(chatId,messageId,text,"");
    }

    public void editCaption(long chatId,long messageId,String text,String videoShape){
        String value=text==null?"":text.trim();
        if(videoShape!=null&&!videoShape.trim().isEmpty())
            value+=encodeVideoShape(videoShape);
        TdApi.FormattedText caption=value.isEmpty()?null:new TdApi.FormattedText(value,null);
        safeSend(new TdApi.EditMessageCaption(chatId,messageId,null,caption,false),actionCallback());
    }

    private boolean isReadableMedia(long chatId, String path, long maxBytes) {
        if (chatId <= 0L || path == null || path.trim().isEmpty()) {
            reportError(new TdApi.Error(400, "Некорректный файл или чат для отправки"));
            return false;
        }
        java.io.File file = new java.io.File(path);
        if (!file.isFile() || !file.canRead() || file.length() <= 0L) {
            reportError(new TdApi.Error(400, "Файл не найден, пуст или недоступен для чтения"));
            return false;
        }
        if (file.length() > maxBytes) {
            reportError(new TdApi.Error(400, "Файл превышает допустимый размер "
                    + (maxBytes / (1024L * 1024L)) + " МБ"));
            return false;
        }
        return true;
    }

    private void sendMessage(long chatId, TdApi.InputMessageContent content) {
        safeSend(new TdApi.SendMessage(chatId, null, null, null, null, content), actionCallback());
    }

    /** Routes synchronous dispatcher failures through the normal operation-error callback. */
    private void safeSend(TdApi.Function<?> function, Callback callback) {
        try {
            requester.send(function, callback);
        } catch (RuntimeException failure) {
            String message = failure.getMessage();
            reportError(new TdApi.Error(500, message == null || message.trim().isEmpty()
                    ? "Не удалось отправить запрос Telegram" : message));
        }
    }

    private Callback actionCallback() {
        return new Callback() {
            @Override public void onResult(TdApi.Object result) { }
            @Override public void onError(TdApi.Error error) { reportError(error); }
        };
    }

    private void reportError(TdApi.Error error) {
        String detail=error==null||error.message==null||error.message.trim().isEmpty()
                ? "Не удалось выполнить действие. Попробуйте ещё раз."
                : "Не удалось выполнить действие: "+error.message;
        if(listener!=null)listener.onOperationError(detail);
    }

    public static String encodeVideoShape(String shape) {
        return NativeCore.encodeVideoShape(shape);
    }

    public static String decodeVideoShape(String caption) {
        return NativeCore.decodeVideoShape(caption);
    }
}
