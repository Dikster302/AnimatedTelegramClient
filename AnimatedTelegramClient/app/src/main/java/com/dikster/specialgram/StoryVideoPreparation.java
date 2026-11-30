package com.dikster.specialgram;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.VideoEncoderSettings;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;

import java.io.File;
import java.util.Collections;

/**
 * Normalizes user-selected videos to Telegram's video-story encoding profile.
 * The export runs asynchronously on Media3's application looper.
 */
public final class StoryVideoPreparation {
    public interface Callback {
        void onPrepared(File file, double durationSeconds);
        void onError(String message);
    }

    private static final long MAX_OUTPUT_BYTES = 30L * 1024L * 1024L;

    private StoryVideoPreparation() { }

    public static void prepare(Context context, Uri input, Callback callback) {
        if (context == null || input == null || callback == null) {
            if (callback != null) callback.onError("Не удалось открыть выбранное видео");
            return;
        }

        File output = null;
        try {
            output = new File(context.getCacheDir(),
                    "specialgram_story_hevc_" + java.util.UUID.randomUUID() + ".mp4");
            final File target = output;
            MediaItem mediaItem = MediaItem.fromUri(input);
            Effect framing = Presentation.createForWidthAndHeight(
                    720, 1280, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP);
            EditedMediaItem edited = new EditedMediaItem.Builder(mediaItem)
                    .setEffects(new Effects(
                            Collections.emptyList(),
                            Collections.singletonList(framing)))
                    .build();

            DefaultEncoderFactory encoderFactory = new DefaultEncoderFactory.Builder(
                    context.getApplicationContext())
                    .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder()
                            .setBitrate(2_500_000)
                            .setiFrameIntervalSeconds(1f)
                            .build())
                    .build();
            final Transformer transformer = new Transformer.Builder(context.getApplicationContext())
                    .setEncoderFactory(encoderFactory)
                    // Telegram validates the encoded frame size, not a rotation hint.
                    .setPortraitEncodingEnabled(true)
                    .setVideoMimeType(MimeTypes.VIDEO_H265)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(new Transformer.Listener() {
                        @Override public void onCompleted(
                                androidx.media3.transformer.Composition composition,
                                ExportResult result) {
                            final double duration;
                            try {
                                duration = validateOutput(target);
                            } catch (Exception failure) {
                                //noinspection ResultOfMethodCallIgnored
                                target.delete();
                                callback.onError(message(failure));
                                return;
                            }
                            // Keep application callback failures separate from media validation,
                            // but do not leave an orphaned export if the UI cannot accept it.
                            try{
                                callback.onPrepared(target, duration);
                            }catch(RuntimeException callbackFailure){
                                //noinspection ResultOfMethodCallIgnored
                                target.delete();
                                callback.onError("Не удалось открыть редактор видеоистории");
                            }
                        }

                        @Override public void onError(
                                androidx.media3.transformer.Composition composition,
                                ExportResult result,
                                ExportException exception) {
                            //noinspection ResultOfMethodCallIgnored
                            target.delete();
                            callback.onError(message(exception));
                        }
                    })
                    .build();
            transformer.start(edited, target.getAbsolutePath());
        } catch (Exception failure) {
            //noinspection ResultOfMethodCallIgnored
            if (output != null) output.delete();
            callback.onError(message(failure));
        }
    }

    private static double validateOutput(File file) throws Exception {
        if (file == null || !file.isFile() || file.length() <= 0L)
            throw new IllegalArgumentException("Пустой результат конвертации");
        if (file.length() > MAX_OUTPUT_BYTES)
            throw new IllegalArgumentException("После сжатия видео превышает лимит 30 МБ");

        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            MediaFormat video = null;
            int videoTrack = -1;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    video = candidate;
                    videoTrack = i;
                    break;
                }
            }
            if (video == null) throw new IllegalArgumentException("В результате нет видеодорожки");
            String mime = video.getString(MediaFormat.KEY_MIME);
            if (!"video/hevc".equals(mime))
                throw new IllegalArgumentException("На устройстве нет доступного HEVC-кодировщика H.265");
            int width = video.getInteger(MediaFormat.KEY_WIDTH);
            int height = video.getInteger(MediaFormat.KEY_HEIGHT);
            if (width != 720 || height != 1280)
                throw new IllegalArgumentException("Не удалось получить разрешение 720×1280");
            if (!video.containsKey(MediaFormat.KEY_DURATION))
                throw new IllegalArgumentException("Не удалось определить длительность видео");
            long durationUs = video.getLong(MediaFormat.KEY_DURATION);
            double duration = durationUs / 1_000_000.0;
            if (duration < 1.0 || duration > 60.0)
                throw new IllegalArgumentException("Длительность видео должна быть от 1 до 60 секунд");

            extractor.selectTrack(videoTrack);
            long lastKeyFrameUs = -1L;
            boolean firstKeyFrame = true;
            while (extractor.getSampleTime() >= 0L) {
                long timeUs = extractor.getSampleTime();
                if ((extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    if (firstKeyFrame && timeUs > 500_000L)
                        throw new IllegalArgumentException("Первый ключевой кадр расположен слишком поздно");
                    firstKeyFrame = false;
                    if (lastKeyFrameUs >= 0L && timeUs - lastKeyFrameUs > 1_500_000L)
                        throw new IllegalArgumentException("Слишком большой интервал между ключевыми кадрами");
                    lastKeyFrameUs = timeUs;
                }
                if (!extractor.advance()) break;
            }
            if (lastKeyFrameUs < 0L)
                throw new IllegalArgumentException("В видео не найдены ключевые кадры");
            if (durationUs - lastKeyFrameUs > 1_500_000L)
                throw new IllegalArgumentException("Последний ключевой кадр расположен слишком рано");
            return duration;
        } finally {
            extractor.release();
        }
    }

    private static String message(Throwable error) {
        if (error == null || error.getMessage() == null || error.getMessage().trim().isEmpty())
            return "не удалось перекодировать видео в H.265";
        return error.getMessage();
    }
}
