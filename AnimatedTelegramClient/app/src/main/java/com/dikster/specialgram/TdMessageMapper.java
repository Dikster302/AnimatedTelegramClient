package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/** Converts TDLib message objects into the UI model without Kotlin-side media branching. */
public final class TdMessageMapper {
    public interface ReplyResolver {
        String findText(long messageId);
    }
    public interface MediaListener {
        void onMediaFile(TdApi.File file, long messageId, String kind);
        default void onMediaFileDeferred(TdApi.File file,long messageId,String kind){
            onMediaFile(file,messageId,kind);
        }
    }

    private static final Map<String,String> LOCAL_VIDEO_NOTE_SHAPES=new ConcurrentHashMap<>();
    private TdMessageMapper() { }

    public static void rememberLocalVideoNoteShape(String path,String shape){
        if(path==null||path.trim().isEmpty())return;
        shape=NativeCore.normalizeVideoShape(shape);
        LOCAL_VIDEO_NOTE_SHAPES.put(path,shape);
        if(LOCAL_VIDEO_NOTE_SHAPES.size()>128){
            java.util.Iterator<String> keys=LOCAL_VIDEO_NOTE_SHAPES.keySet().iterator();
            while(LOCAL_VIDEO_NOTE_SHAPES.size()>96&&keys.hasNext())
                LOCAL_VIDEO_NOTE_SHAPES.remove(keys.next());
        }
    }

    public static List<TgReaction> mapReactions(TdApi.MessageInteractionInfo info) {
        if (info == null || info.reactions == null || info.reactions.reactions == null)
            return Collections.emptyList();
        List<TgReaction> result = new ArrayList<>();
        for (TdApi.MessageReaction reaction : info.reactions.reactions) {
            if (reaction.type instanceof TdApi.ReactionTypeEmoji) {
                String emoji = ((TdApi.ReactionTypeEmoji) reaction.type).emoji;
                result.add(new TgReaction(emoji, reaction.totalCount, reaction.isChosen));
            }
        }
        return result;
    }

    public static TgMessage map(TdApi.Message message, long readMarker,
                                ReplyResolver replies, MediaListener media) {
        TgMessage mapped=mapInternal(message,readMarker,replies,media);
        return mapped==null?null:mapped.withSenderId(senderIdentity(message.senderId));
    }

    private static TgMessage mapInternal(TdApi.Message message,long readMarker,
                                         ReplyResolver replies,MediaListener media) {
        TdApi.MessageContent content = message.content;
        List<TgReaction> reactions = mapReactions(message.interactionInfo);
        long replyId = 0L;
        String replyText = "";
        if (message.replyTo instanceof TdApi.MessageReplyToMessage) {
            TdApi.MessageReplyToMessage reply = (TdApi.MessageReplyToMessage) message.replyTo;
            replyId = reply.messageId;
            if (replies != null) replyText = safe(replies.findText(replyId));
            if (replyText.isEmpty() && reply.content instanceof TdApi.MessageText) {
                replyText = safe(((TdApi.MessageText) reply.content).text.text);
            }
        }
        boolean read = message.isOutgoing && message.id <= readMarker;

        if(content instanceof TdApi.MessageLiveLocation){
            TdApi.LiveLocation live=((TdApi.MessageLiveLocation)content).location;
            TdApi.Location point=live==null?null:live.location;
            String coordinates=point==null?"":Double.toString(point.latitude)+","+Double.toString(point.longitude);
            int livePeriod=live==null?0:live.livePeriod;
            return new TgMessage(message.id,"📍 Геопозиция в реальном времени",
                    message.isOutgoing,message.date,read,"circle","",replyId,replyText,
                    reactions,"","location",coordinates,"live","application/geo+json",
                    livePeriod,0L,message.isPinned);
        }
        if(content instanceof TdApi.MessageLocation){
            TdApi.Location point=((TdApi.MessageLocation)content).location;
            String coordinates=point==null?"":Double.toString(point.latitude)+","+Double.toString(point.longitude);
            return new TgMessage(message.id,"📍 Местоположение",message.isOutgoing,message.date,read,
                    "circle","",replyId,replyText,reactions,"","location",coordinates,
                    "", "application/geo+json",0,0L,message.isPinned);
        }
        if(content instanceof TdApi.MessageCall){
            TdApi.MessageCall call=(TdApi.MessageCall)content;
            String callType=call.isVideo?"видеозвонок":"звонок";
            String summary;
            if(call.discardReason instanceof TdApi.CallDiscardReasonMissed)
                summary=message.isOutgoing?"Нет ответа":"Пропущенный "+callType;
            else if(call.discardReason instanceof TdApi.CallDiscardReasonDeclined)
                summary=message.isOutgoing?"Звонок отклонён":"Вы отклонили звонок";
            else if(call.discardReason instanceof TdApi.CallDiscardReasonDisconnected)
                summary="Соединение прервано";
            else if(call.discardReason instanceof TdApi.CallDiscardReasonHungUp)
                summary=message.isOutgoing?"Вы завершили звонок":"Звонок завершён";
            else summary=(message.isOutgoing?"Исходящий ":"Входящий ")+callType;
            if(call.duration>0)summary+=" · "+formatCallDuration(call.duration);
            return new TgMessage(message.id,(call.isVideo?"📹 ":"📞 ")+summary,
                    message.isOutgoing,message.date,read,"circle","",replyId,replyText,
                    reactions,"","","","","",0,0L,message.isPinned);
        }
        if(content instanceof TdApi.MessageContact){
            TdApi.Contact contact=((TdApi.MessageContact)content).contact;
            String name=(safe(contact.firstName)+" "+safe(contact.lastName)).trim();
            if(name.isEmpty())name="Контакт";
            String phone=safe(contact.phoneNumber);
            return new TgMessage(message.id,phone.isEmpty()?name:name+"\n"+phone,
                    message.isOutgoing,message.date,read,"circle","",replyId,replyText,
                    reactions,"","contact","",name,"",0,0L,message.isPinned);
        }
        if (content instanceof TdApi.MessagePhoto) {
            TdApi.Photo photo = ((TdApi.MessagePhoto) content).photo;
            TdApi.PhotoSize[] sizes = photo == null ? null : photo.sizes;
            TdApi.File file = sizes == null || sizes.length == 0 || sizes[sizes.length - 1] == null
                    ? null : sizes[sizes.length - 1].photo;
            String path = localPath(file);
            if (needsDownload(file) && media != null)
                media.onMediaFile(file, message.id, "photo");
            String caption = ((TdApi.MessagePhoto) content).caption == null ? "" :
                    safe(((TdApi.MessagePhoto) content).caption.text);
            return new TgMessage(message.id, caption.isEmpty() ? "📷 Фото" : caption,
                    message.isOutgoing, message.date, read, "circle", "", replyId, replyText,
                    reactions, path, "photo", path, "", "", 0, fileSize(file),
                    message.isPinned);
        }
        if (content instanceof TdApi.MessageDocument) {
            TdApi.Document document = ((TdApi.MessageDocument) content).document;
            TdApi.File file = document.document;
            notifyMedia(media, file, message.id, "document");
            String caption = ((TdApi.MessageDocument) content).caption == null ? "" :
                    safe(((TdApi.MessageDocument) content).caption.text);
            String name = safe(document.fileName);
            return new TgMessage(message.id, caption.isEmpty() ? "📎 " + (name.isEmpty() ? "Файл" : name) : caption,
                    message.isOutgoing, message.date, read, "circle", "", replyId, replyText,
                    reactions, "", "document", localPath(file), name, safe(document.mimeType),
                    0, fileSize(file), message.isPinned);
        }
        if (content instanceof TdApi.MessageSticker) {
            TdApi.Sticker sticker = ((TdApi.MessageSticker) content).sticker;
            TdApi.File file = sticker.sticker;
            notifyMedia(media, file, message.id, "sticker");
            String stickerMime=sticker.format instanceof TdApi.StickerFormatWebm
                    ?"video/webm":sticker.format instanceof TdApi.StickerFormatTgs
                    ?"application/x-tgsticker":"image/webp";
            return new TgMessage(message.id, safe(sticker.emoji).isEmpty() ? "Стикер" : sticker.emoji,
                    message.isOutgoing, message.date, read, "circle", "", replyId, replyText,
                    reactions, "", "sticker", localPath(file), "", stickerMime,
                    0, fileSize(file), message.isPinned);
        }
        if (content instanceof TdApi.MessageAnimation) {
            TdApi.Animation animation = ((TdApi.MessageAnimation) content).animation;
            TdApi.File file = animation.animation;
            notifyMedia(media, file, message.id, "animation");
            String caption = ((TdApi.MessageAnimation) content).caption == null ? "" :
                    safe(((TdApi.MessageAnimation) content).caption.text);
            return new TgMessage(message.id, caption.isEmpty() ? "GIF" : caption,
                    message.isOutgoing, message.date, read, "circle", "", replyId, replyText,
                    reactions, "", "animation", localPath(file), "", safe(animation.mimeType),
                    0, fileSize(file), message.isPinned);
        }
        if (content instanceof TdApi.MessageAudio) {
            TdApi.Audio audio = ((TdApi.MessageAudio) content).audio;
            TdApi.File file = audio.audio;
            notifyMedia(media, file, message.id, "audio");
            String title = safe(audio.title);
            String performer = safe(audio.performer);
            String name = performer.isEmpty() ? title : title.isEmpty() ? performer : performer + " — " + title;
            String caption=((TdApi.MessageAudio)content).caption==null?""
                    :safe(((TdApi.MessageAudio)content).caption.text);
            return new TgMessage(message.id, caption.isEmpty()
                    ? "🎵 " + (title.isEmpty() ? "Аудио" : title) : caption,
                    message.isOutgoing, message.date, read, "circle", "", replyId, replyText,
                    reactions, "", "audio", localPath(file), name, safe(audio.mimeType),
                    audio.duration, fileSize(file), message.isPinned);
        }
        if (content instanceof TdApi.MessageVoiceNote) {
            TdApi.VoiceNote voice = ((TdApi.MessageVoiceNote) content).voiceNote;
            TdApi.File file = voice.voice;
            notifyMedia(media, file, message.id, "voice");
            return new TgMessage(message.id, "🎤 Голосовое сообщение", message.isOutgoing,
                    message.date, read, "circle", "", replyId, replyText, reactions, "", "voice",
                    localPath(file), "Голосовое сообщение", safe(voice.mimeType),
                    voice.duration, fileSize(file), message.isPinned, voice.waveform);
        }
        if (content instanceof TdApi.MessageVideo) {
            TdApi.Video video = ((TdApi.MessageVideo) content).video;
            TdApi.File file = video.video;
            String caption = ((TdApi.MessageVideo) content).caption == null ? "" :
                    safe(((TdApi.MessageVideo) content).caption.text);
            String shape = TdMessageActionsController.decodeVideoShape(caption);
            String shapeMarker=TdMessageActionsController.encodeVideoShape(shape);
            boolean hasShapeMarker=caption.contains(shapeMarker);
            // Ordinary Telegram videos stay rectangular. Only videos carrying an
            // explicit Specialgram marker use the selected custom clipping shape.
            if(!hasShapeMarker)shape="rect";
            String visibleCaption=hasShapeMarker?caption.replace(shapeMarker,"").trim():caption.trim();
            if(needsDownload(file)&&media!=null)media.onMediaFileDeferred(file,message.id,"video");
            return new TgMessage(message.id, visibleCaption.isEmpty()
                    ? ("rect".equals(shape) ? "🎥 Видео"
                    : "🎥 Видео · " + TdMessageTextFormatter.videoShapeTitle(shape)) : visibleCaption,
                    message.isOutgoing, message.date, read, shape, localPath(file), replyId,
                    replyText, reactions, "", "video", localPath(file), "", safe(video.mimeType),
                    video.duration, fileSize(file), message.isPinned);
        }
        if (content instanceof TdApi.MessageVideoNote) {
            TdApi.File file = ((TdApi.MessageVideoNote) content).videoNote.video;
            if(needsDownload(file)&&media!=null)media.onMediaFileDeferred(file,message.id,"videoNote");
            String path=localPath(file);
            // Map.getOrDefault evaluates its fallback eagerly; avoid reading the MP4
            // tail from disk when this process already knows the local outgoing shape.
            String shape=LOCAL_VIDEO_NOTE_SHAPES.get(path);
            if(shape==null)shape=VideoNoteProcessor.readShape(path);
            shape=NativeCore.normalizeVideoShape(shape);
            return new TgMessage(message.id, "🎥 Видеокружок", message.isOutgoing, message.date,
                    read, shape, path, replyId, replyText,
                    reactions, "", "videoNote", path, "", "video/mp4",
                    ((TdApi.MessageVideoNote)content).videoNote.duration, fileSize(file), message.isPinned);
        }
        return new TgMessage(message.id, TdMessageTextFormatter.display(content),
                message.isOutgoing, message.date, read, "circle", "", replyId, replyText,
                reactions, "", "", "", "", "", 0, 0L, message.isPinned);
    }

    private static long senderIdentity(TdApi.MessageSender sender){
        if(sender instanceof TdApi.MessageSenderUser)
            return ((TdApi.MessageSenderUser)sender).userId;
        if(sender instanceof TdApi.MessageSenderChat)
            return -Math.abs(((TdApi.MessageSenderChat)sender).chatId);
        return 0L;
    }

    private static void notifyMedia(MediaListener listener, TdApi.File file,
                                    long messageId, String kind) {
        if (listener != null && needsDownload(file)) listener.onMediaFile(file, messageId, kind);
    }

    private static boolean needsDownload(TdApi.File file) {
        return file != null && (file.local == null || !file.local.isDownloadingCompleted
                || safe(file.local.path).trim().isEmpty()
                || !new java.io.File(file.local.path).isFile());
    }

    private static String localPath(TdApi.File file) {
        if (file == null || file.local == null || !file.local.isDownloadingCompleted
                || safe(file.local.path).trim().isEmpty()
                || !new java.io.File(file.local.path).isFile()) return "";
        return file.local.path;
    }

    private static long fileSize(TdApi.File file) {
        return file == null ? 0L : file.size;
    }

    private static String formatCallDuration(int seconds){
        int safeSeconds=Math.max(0,seconds);
        if(safeSeconds>=3600)return String.format(java.util.Locale.ROOT,"%d:%02d:%02d",
                safeSeconds/3600,(safeSeconds/60)%60,safeSeconds%60);
        return String.format(java.util.Locale.ROOT,"%02d:%02d",
                safeSeconds/60,safeSeconds%60);
    }

    private static String safe(String value) { return value == null ? "" : value; }
}
