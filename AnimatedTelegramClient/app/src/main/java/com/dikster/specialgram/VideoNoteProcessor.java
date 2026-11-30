package com.dikster.specialgram;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import androidx.media3.common.MediaItem;
import androidx.media3.effect.Crop;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;

/** Center-crops a camera recording into Telegram-compatible square H.264 video-note media. */
public final class VideoNoteProcessor {
    public interface Callback { void onReady(File file,int durationSeconds); void onError(String message); }
    private VideoNoteProcessor() {}

    public static void process(Context context,File input,Callback callback) {
        process(context,input,"circle",callback);
    }

    public static void process(Context context,File input,String requestedShape,Callback callback) {
        if(context==null||input==null||!input.isFile()||input.length()<=0L){
            if(callback!=null)callback.onError("Видеозапись не найдена или пуста");
            return;
        }
        final String shape=normalizeShape(requestedShape);
        MediaMetadataRetriever metadata=new MediaMetadataRetriever();
        final int width,height,duration;
        final long clipDurationMs;
        try {
            metadata.setDataSource(input.getAbsolutePath());
            int rawWidth=Integer.parseInt(metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int rawHeight=Integer.parseInt(metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int rotation=0;
            String rotationValue=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if(rotationValue!=null)rotation=Integer.parseInt(rotationValue);
            width=(rotation==90||rotation==270)?rawHeight:rawWidth;
            height=(rotation==90||rotation==270)?rawWidth:rawHeight;
            String durationValue=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long sourceDuration=durationValue==null?0L:Long.parseLong(durationValue);
            duration=sourceDuration<=0L?0:(int)Math.ceil(sourceDuration/1000.0);
            clipDurationMs=Math.min(sourceDuration,60000L);
            if(width<=0||height<=0||duration<1||sourceDuration>61000L)
                throw new IllegalArgumentException("Неверная длительность или размер видеозаписи");
        } catch(Exception error) {
            releaseMetadata(metadata);
            if(callback!=null)callback.onError("Не удалось прочитать видеозапись");
            return;
        }
        releaseMetadata(metadata);

        File output=null;
        try {
            float halfX=1f,halfY=1f;
            if(width>height)halfX=(float)height/(float)width;
            else if(height>width)halfY=(float)width/(float)height;
            Crop crop=new Crop(-halfX,halfX,-halfY,halfY);
            Effects effects=new Effects(Collections.emptyList(),Arrays.asList(
                    crop,Presentation.createForWidthAndHeight(512,512,Presentation.LAYOUT_SCALE_TO_FIT)));
            MediaItem clipped=new MediaItem.Builder().setUri(Uri.fromFile(input))
                    .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(0L).setEndPositionMs(clipDurationMs).build()).build();
            EditedMediaItem edited=new EditedMediaItem.Builder(clipped).setEffects(effects).build();
            output=new File(context.getCacheDir(),"specialgram_note_square_"+java.util.UUID.randomUUID()+".mp4");
            final File target=output;
            Transformer transformer=new Transformer.Builder(context)
                    .addListener(new Transformer.Listener(){
                        @Override public void onCompleted(Composition composition,ExportResult result) {
                            try{
                                validateOutput(target);
                                if(!appendShapeMetadata(target,shape)){
                                    //noinspection ResultOfMethodCallIgnored
                                    target.delete();
                                    if(callback!=null)callback.onError("Не удалось сохранить форму видеокружка");
                                    return;
                                }
                                if(callback!=null)callback.onReady(target,Math.min(60,duration));
                            }catch(Exception validationError){
                                //noinspection ResultOfMethodCallIgnored
                                target.delete();
                                if(callback!=null)callback.onError("Получен некорректный файл видеокружка");
                            }
                        }
                        @Override public void onError(Composition composition,ExportResult result,ExportException exception) {
                            //noinspection ResultOfMethodCallIgnored
                            target.delete();
                            if(callback!=null)callback.onError("Не удалось обрезать видео до круглого формата: "+
                                    (exception.getMessage()==null?"ошибка обработки":exception.getMessage()));
                        }
                    }).build();
            transformer.start(edited,target.getAbsolutePath());
        } catch(Exception error) {
            if(output!=null){
                //noinspection ResultOfMethodCallIgnored
                output.delete();
            }
            if(callback!=null)callback.onError("Не удалось обработать видеокружок");
        }
    }
    private static void validateOutput(File file) throws Exception {
        if(file==null||!file.isFile()||file.length()<=0L)
            throw new IllegalArgumentException("Пустой видеокружок");
        android.media.MediaExtractor extractor=new android.media.MediaExtractor();
        try{
            extractor.setDataSource(file.getAbsolutePath());
            boolean validVideo=false;
            for(int i=0;i<extractor.getTrackCount();i++){
                android.media.MediaFormat format=extractor.getTrackFormat(i);
                String mime=format.getString(android.media.MediaFormat.KEY_MIME);
                if(mime==null||!mime.startsWith("video/"))continue;
                if(!"video/avc".equals(mime)
                        ||format.getInteger(android.media.MediaFormat.KEY_WIDTH)!=512
                        ||format.getInteger(android.media.MediaFormat.KEY_HEIGHT)!=512
                        ||!format.containsKey(android.media.MediaFormat.KEY_DURATION))
                    throw new IllegalArgumentException("Неверный формат видеокружка");
                long durationUs=format.getLong(android.media.MediaFormat.KEY_DURATION);
                if(durationUs<1_000_000L||durationUs>60_000_000L)
                    throw new IllegalArgumentException("Неверная длительность видеокружка");
                validVideo=true;
                break;
            }
            if(!validVideo)throw new IllegalArgumentException("В видеокружке нет видеодорожки");
        }finally{
            extractor.release();
        }
    }

    private static void releaseMetadata(MediaMetadataRetriever metadata) {
        try { metadata.release(); }
        catch (Exception ignored) { }
    }

    private static String normalizeShape(String shape) {
        if("square".equals(shape)||"rounded".equals(shape)||"heart".equals(shape)
                ||"star".equals(shape)||"hexagon".equals(shape))return shape;
        return "circle";
    }

    /** Stores the Specialgram-only shape in a standards-compliant MP4 UUID box. */
    private static boolean appendShapeMetadata(File file,String shape) {
        if("circle".equals(shape))return true;
        byte[] payload=("SPECIALGRAM_VIDEONOTE_SHAPE:"+shape+";")
                .getBytes(StandardCharsets.US_ASCII);
        byte[] userType=new byte[]{
                0x53,0x50,0x47,0x52,0x41,0x4D,0x56,0x4E,
                0x4F,0x54,0x45,0x53,0x48,0x41,0x50,0x45
        };
        try(FileOutputStream stream=new FileOutputStream(file,true)){
            ByteBuffer header=ByteBuffer.allocate(24);
            header.putInt(24+payload.length);
            header.putInt(0x75756964); // "uuid"
            header.put(userType);
            stream.write(header.array());
            stream.write(payload);
            stream.flush();
            return true;
        }catch(Exception error){return false;}
    }

    /** Reads the optional Specialgram shape marker; ordinary Telegram notes remain circles. */
    public static String readShape(String path) {
        if(path==null||path.trim().isEmpty())return "circle";
        File file=new File(path);
        if(!file.isFile())return "circle";
        final String marker="SPECIALGRAM_VIDEONOTE_SHAPE:";
        try(RandomAccessFile input=new RandomAccessFile(file,"r")){
            long length=input.length();
            int count=(int)Math.min(4096L,length);
            byte[] tail=new byte[count];
            input.seek(length-count);
            input.readFully(tail);
            String value=new String(tail,StandardCharsets.US_ASCII);
            int start=value.lastIndexOf(marker);
            if(start<16)return "circle";
            byte[] expectedUserType=new byte[]{
                    0x53,0x50,0x47,0x52,0x41,0x4D,0x56,0x4E,
                    0x4F,0x54,0x45,0x53,0x48,0x41,0x50,0x45
            };
            for(int i=0;i<expectedUserType.length;i++){
                if(value.charAt(start-16+i)!=(char)(expectedUserType[i]&0xFF))return "circle";
            }
            int end=value.indexOf(';',start+marker.length());
            if(end<0)return "circle";
            return normalizeShape(value.substring(start+marker.length(),end));
        }catch(Exception ignored){return "circle";}
    }

}
