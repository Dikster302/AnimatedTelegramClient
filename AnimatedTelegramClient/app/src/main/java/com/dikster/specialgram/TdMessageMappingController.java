package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.Map;


/** Bridges TDLib message conversion to the application's current reply and download state. */
public final class TdMessageMappingController {
    public interface Listener {
        String replyText(long messageId);
        void enqueueMediaFile(TdApi.File file, long chatId, long messageId, String kind);
    }

    private final Listener listener;
    private final Map<Integer, TdPair<Long, Long>> videoFileToMessage;
    private final Map<Integer, TdPair<Long, Long>> mediaFileToMessage;
    private final Map<String,TdApi.File> deferredVideoFiles=new java.util.concurrent.ConcurrentHashMap<>();

    public TdMessageMappingController(Listener listener,
                                      Map<Integer, TdPair<Long, Long>> videoFileToMessage,
                                      Map<Integer, TdPair<Long, Long>> mediaFileToMessage) {
        if (listener == null) throw new IllegalArgumentException("listener == null");
        this.listener = listener;
        this.videoFileToMessage = videoFileToMessage;
        this.mediaFileToMessage = mediaFileToMessage;
    }

    public TgMessage map(TdApi.Message message,long readMarker){
        return TdMessageMapper.map(message,readMarker,listener::replyText,new TdMessageMapper.MediaListener(){
            @Override public void onMediaFile(TdApi.File file,long messageId,String kind){
                rememberAndQueue(file,message.chatId,messageId,kind);
            }
            @Override public void onMediaFileDeferred(TdApi.File file,long messageId,String kind){
                TdPair<Long,Long> key=new TdPair<>(message.chatId,messageId);
                videoFileToMessage.put(file.id,key);
                mediaFileToMessage.put(file.id,key);
                deferredVideoFiles.put(message.chatId+":"+messageId,file);
            }
            private void rememberAndQueue(TdApi.File file,long chatId,long messageId,String kind){
                TdPair<Long,Long> key=new TdPair<>(chatId,messageId);
                if("video".equals(kind)||"videoNote".equals(kind))videoFileToMessage.put(file.id,key);
                mediaFileToMessage.put(file.id,key);
                listener.enqueueMediaFile(file,chatId,messageId,kind);
            }
        });
    }

    public boolean downloadVideo(long chatId,long messageId){
        TdApi.File file=deferredVideoFiles.remove(chatId+":"+messageId);
        if(file==null)return false;
        listener.enqueueMediaFile(file,chatId,messageId,"video");
        return true;
    }
}
