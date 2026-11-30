package com.dikster.specialgram;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;
import java.io.File;
import java.util.Locale;


/** File preparation and media validation shared by Specialgram UI flows. */
public final class MediaPreparation {
    private MediaPreparation() { }

    public static TdPair<File, Double> prepareStoryVideo(Context context, Uri uri) throws Exception {
        File file = new File(context.getCacheDir(),
                "specialgram_story_video_" + System.currentTimeMillis() + ".mp4");
        try {
            try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("Не удалось открыть видео");
                try (java.io.OutputStream output = new java.io.FileOutputStream(file)) {
                    byte[] buffer = new byte[64 * 1024];
                    long total = 0L;
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        total += count;
                        require(total <= 30L * 1024L * 1024L,
                                "Размер видео должен быть не более 30 МБ");
                        output.write(buffer, 0, count);
                    }
                }
            }
            require(file.length() > 0L, "Выбран пустой видеофайл");

            MediaExtractor extractor = new MediaExtractor();
            try {
                extractor.setDataSource(file.getAbsolutePath());
                MediaFormat videoFormat = null;
                int videoTrack = -1;
                for (int i = 0; i < extractor.getTrackCount(); i++) {
                    MediaFormat candidate = extractor.getTrackFormat(i);
                    String mime = candidate.getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("video/")) {
                        videoFormat = candidate;
                        videoTrack = i;
                        break;
                    }
                }
                require(videoFormat != null, "В файле не найдена видеодорожка");
                String mime = videoFormat.getString(MediaFormat.KEY_MIME);
                require("video/hevc".equals(mime),
                        "Видеоистории Telegram требуют кодек H.265 (HEVC)");
                int width = videoFormat.getInteger(MediaFormat.KEY_WIDTH);
                int height = videoFormat.getInteger(MediaFormat.KEY_HEIGHT);
                require(width == 720 && height == 1280,
                        "Для видеоистории требуется разрешение ровно 720×1280");
                require(videoFormat.containsKey(MediaFormat.KEY_DURATION),
                        "Не удалось определить длительность видео");
                long durationUs = videoFormat.getLong(MediaFormat.KEY_DURATION);
                double duration = durationUs / 1_000_000.0;
                require(duration >= 1.0 && duration <= 60.0,
                        "Длительность видео должна быть от 1 до 60 секунд");

                extractor.selectTrack(videoTrack);
                long lastKeyFrameUs = -1L;
                boolean firstSample = true;
                while (extractor.getSampleTime() >= 0L) {
                    long sampleTimeUs = extractor.getSampleTime();
                    int flags = extractor.getSampleFlags();
                    if ((flags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        if (firstSample) {
                            require(sampleTimeUs <= 500_000L,
                                    "Первый ключевой кадр должен быть в начале видео");
                            firstSample = false;
                        }
                        if (lastKeyFrameUs >= 0L) {
                            require(sampleTimeUs - lastKeyFrameUs <= 1_500_000L,
                                    "В видеоистории ключевые кадры должны идти примерно каждую секунду");
                        }
                        lastKeyFrameUs = sampleTimeUs;
                    }
                    if (!extractor.advance()) break;
                }
                require(lastKeyFrameUs >= 0L, "В видеоистории не найдены ключевые кадры");
                return new TdPair<>(file, duration);
            } finally {
                extractor.release();
            }
        } catch (Exception error) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            throw error;
        }
    }

    public static File prepareProfilePhoto(Context context, Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Не удалось открыть фотографию");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        require(bounds.outWidth > 0 && bounds.outHeight > 0, "Некорректное изображение");
        int sample = 1;
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded;
        try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
            decoded = input == null ? null : BitmapFactory.decodeStream(input, null, options);
        }
        if (decoded == null) throw new IllegalStateException("Не удалось прочитать фотографию");
        Bitmap oriented = decoded, cropped = null, scaled = null;
        try {
            oriented = applyExifOrientation(context, uri, decoded);
            int side = Math.min(oriented.getWidth(), oriented.getHeight());
            cropped = Bitmap.createBitmap(oriented, (oriented.getWidth() - side) / 2,
                    (oriented.getHeight() - side) / 2, side, side);
            scaled = Bitmap.createScaledBitmap(cropped, 640, 640, true);
            File target = new File(context.getCacheDir(),
                    "specialgram_profile_" + System.currentTimeMillis() + ".jpg");
            try {
                try (java.io.OutputStream output = new java.io.FileOutputStream(target)) {
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, output))
                        throw new IllegalStateException("Не удалось сохранить фотографию");
                }
                require(target.length() <= 10L * 1024L * 1024L, "Фото профиля превышает 10 МБ");
                return target;
            } catch (Exception failure) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                throw failure;
            }
        } finally {
            if (oriented != decoded && !oriented.isRecycled()) oriented.recycle();
            if (!decoded.isRecycled()) decoded.recycle();
            if (cropped != null && cropped != oriented && cropped != decoded && !cropped.isRecycled()) cropped.recycle();
            if (scaled != null && scaled != cropped && scaled != oriented && scaled != decoded && !scaled.isRecycled()) scaled.recycle();
        }
    }

    public static File prepareStoryPhoto(Context context, Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Не удалось открыть изображение");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        require(bounds.outWidth > 0 && bounds.outHeight > 0, "Некорректное изображение");
        int sample = 1;
        while (bounds.outWidth / sample > 2160 || bounds.outHeight / sample > 3840) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded;
        try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
            decoded = input == null ? null : BitmapFactory.decodeStream(input, null, options);
        }
        if (decoded == null) throw new IllegalStateException("Не удалось прочитать изображение");
        Bitmap oriented = null, cropped = null, outputBitmap = null;
        try {
            oriented = applyExifOrientation(context, uri, decoded);
            float targetRatio = 9f / 16f;
            float sourceRatio = (float) oriented.getWidth() / oriented.getHeight();
            int cropWidth, cropHeight;
            if (sourceRatio > targetRatio) {
                cropHeight = oriented.getHeight();
                cropWidth = Math.max(1, (int) (cropHeight * targetRatio));
            } else {
                cropWidth = oriented.getWidth();
                cropHeight = Math.max(1, (int) (cropWidth / targetRatio));
            }
            cropped = Bitmap.createBitmap(oriented, (oriented.getWidth() - cropWidth) / 2,
                    (oriented.getHeight() - cropHeight) / 2, cropWidth, cropHeight);
            outputBitmap = Bitmap.createScaledBitmap(cropped, 1080, 1920, true);
            File target = new File(context.getCacheDir(),
                    "specialgram_story_" + System.currentTimeMillis() + ".jpg");
            try {
                int quality = 90;
                do {
                    try (java.io.OutputStream output = new java.io.FileOutputStream(target)) {
                        if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, quality, output))
                            throw new IllegalStateException("Не удалось сжать изображение");
                    }
                    quality -= 5;
                } while (target.length() > 10L * 1024L * 1024L && quality >= 70);
                require(target.length() <= 10L * 1024L * 1024L, "Фото превышает лимит Telegram 10 МБ");
                return target;
            } catch (Exception failure) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                throw failure;
            }
        } finally {
            if (oriented != null && oriented != decoded && !oriented.isRecycled()) oriented.recycle();
            if (!decoded.isRecycled()) decoded.recycle();
            if (cropped != null && cropped != decoded && cropped != oriented && !cropped.isRecycled()) cropped.recycle();
            if (outputBitmap != null && outputBitmap != cropped && outputBitmap != decoded
                    && outputBitmap != oriented && !outputBitmap.isRecycled()) outputBitmap.recycle();
        }
    }

    private static Bitmap applyExifOrientation(Context context, Uri uri, Bitmap source) {
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input != null) {
                ExifInterface exif = new ExifInterface(input);
                orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
            }
        } catch (Exception ignored) { return source; }
        android.graphics.Matrix transform = new android.graphics.Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                transform.setScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                transform.setRotate(180f); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                transform.setScale(1f, -1f); break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                transform.setRotate(90f); transform.postScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                transform.setRotate(90f); break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                transform.setRotate(270f); transform.postScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                transform.setRotate(270f); break;
            default: return source;
        }
        try {
            return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(),
                    transform, true);
        } catch (RuntimeException ignored) { return source; }
    }

    public static File prepareOutgoingMedia(Context context, Uri uri, String prefix, long maxBytes)
            throws Exception {
        String name = null;
        try (android.database.Cursor cursor = context.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        }
        if (name != null) {
            name = name.substring(name.lastIndexOf('/') + 1);
            if (name.length() > 100) name = name.substring(0, 100);
        }
        String extension = "";
        if (name != null && name.contains(".")) {
            String candidate = name.substring(name.lastIndexOf('.') + 1);
            if (candidate.matches("[A-Za-z0-9]{1,8}")) extension = "." + candidate;
        }
        if ("specialgram_animation".equals(prefix)) extension = ".gif";
        File target = new File(context.getCacheDir(),
                prefix + "_" + System.currentTimeMillis() + extension);
        try {
            try (java.io.InputStream input = context.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("Не удалось открыть выбранный файл");
                try (java.io.OutputStream output = new java.io.FileOutputStream(target)) {
                    byte[] buffer = new byte[64 * 1024];
                    long total = 0L;
                    int count;
                    while ((count = input.read(buffer)) >= 0) {
                        total += count;
                        require(total <= maxBytes, "Файл превышает лимит "
                                + (maxBytes / (1024L * 1024L)) + " МБ");
                        output.write(buffer, 0, count);
                    }
                }
            }
            require(target.length() > 0L, "Выбран пустой файл");
            return target;
        } catch (Exception error) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw error;
        }
    }

    public static File prepareOutgoingGif(Context context, Uri uri) throws Exception {
        String mime=context.getContentResolver().getType(uri);
        String displayName=null;
        try(android.database.Cursor cursor=context.getContentResolver().query(
                uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst())displayName=cursor.getString(0);
        }
        boolean namedGif=displayName!=null&&displayName.toLowerCase(Locale.US).endsWith(".gif");
        if(!"image/gif".equalsIgnoreCase(mime)&&!namedGif)
            throw new IllegalArgumentException("Выбранный файл не распознан как GIF");
        File copied=prepareOutgoingMedia(context,uri,"specialgram_animation",20L*1024L*1024L);
        try(java.io.InputStream input=new java.io.FileInputStream(copied)){
            byte[] signature=new byte[6];
            if(input.read(signature)!=6||!(new String(signature,java.nio.charset.StandardCharsets.US_ASCII)
                    .equals("GIF87a")||new String(signature,java.nio.charset.StandardCharsets.US_ASCII).equals("GIF89a")))
                throw new IllegalArgumentException("Файл повреждён или не является GIF-анимацией");
        }catch(Exception error){copied.delete();throw error;}
        if(!copied.getName().toLowerCase(Locale.US).endsWith(".gif")){
            File renamed=new File(context.getCacheDir(),copied.getName()+".gif");
            if(!copied.renameTo(renamed)){copied.delete();throw new IllegalStateException("Не удалось подготовить GIF-файл");}
            copied=renamed;
        }
        return copied;
    }

    public static File prepareOutgoingSticker(Context context, Uri uri) throws Exception {
        String mime = context.getContentResolver().getType(uri);
        String displayName = null;
        try (android.database.Cursor cursor = context.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) displayName = cursor.getString(0);
        }
        boolean namedWebp = displayName != null
                && displayName.toLowerCase(Locale.US).endsWith(".webp");
        if (!"image/webp".equalsIgnoreCase(mime) && !namedWebp)
            throw new IllegalArgumentException("Выберите стикер в формате WebP");
        File copied = prepareOutgoingMedia(context, uri, "specialgram_sticker", 5L * 1024L * 1024L);
        try {
            validateStaticWebpSticker(copied);
        } catch (Exception error) {
            copied.delete();
            throw error;
        }
        if (!copied.getName().toLowerCase(Locale.US).endsWith(".webp")) {
            File renamed = new File(context.getCacheDir(), copied.getName() + ".webp");
            if (!copied.renameTo(renamed)) {
                copied.delete();
                throw new IllegalStateException("Не удалось подготовить файл стикера");
            }
            copied = renamed;
        }
        return copied;
    }

    /** Validates a single-frame WebP sticker without decoding its full pixel buffer. */
    static void validateStaticWebpSticker(File file) throws Exception {
        if (file == null || !file.isFile() || file.length() < 20L
                || file.length() > 5L * 1024L * 1024L)
            throw new IllegalArgumentException("Недопустимый размер файла WebP");
        long length = file.length();
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(file, "r")) {
            byte[] header = new byte[12];
            input.readFully(header);
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                    || header[8] != 'W' || header[9] != 'E'
                    || header[10] != 'B' || header[11] != 'P')
                throw new IllegalArgumentException("Файл повреждён или не является WebP");
            long riffSize = readUint32Le(header, 4);
            if (riffSize + 8L != length)
                throw new IllegalArgumentException("Некорректная длина контейнера WebP");
            boolean imageChunk = false;
            boolean animated = false;
            long offset = 12L;
            while (offset + 8L <= length) {
                input.seek(offset);
                byte[] chunkHeader = new byte[8];
                input.readFully(chunkHeader);
                String type = new String(chunkHeader, 0, 4,
                        java.nio.charset.StandardCharsets.US_ASCII);
                long chunkSize = readUint32Le(chunkHeader, 4);
                long payload = offset + 8L;
                long next = payload + chunkSize + (chunkSize & 1L);
                if (chunkSize > length || next > length || next <= offset)
                    throw new IllegalArgumentException("Повреждённая структура WebP");
                if ("ANIM".equals(type) || "ANMF".equals(type)) animated = true;
                if ("VP8 ".equals(type) || "VP8L".equals(type)) imageChunk = true;
                if ("VP8X".equals(type)) {
                    if (chunkSize < 10L)
                        throw new IllegalArgumentException("Повреждённый заголовок WebP");
                    input.seek(payload);
                    int flags = input.readUnsignedByte();
                    if ((flags & 0x02) != 0) animated = true;
                }
                offset = next;
            }
            if (offset != length || !imageChunk)
                throw new IllegalArgumentException("В WebP не найден корректный кадр");
            if (animated)
                throw new IllegalArgumentException("Анимированные WebP пока не поддерживаются; выберите статический стикер");
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                || bounds.outWidth > 4096 || bounds.outHeight > 4096)
            throw new IllegalArgumentException("Недопустимые размеры стикера WebP");
    }

    private static long readUint32Le(byte[] bytes, int offset) {
        return (bytes[offset] & 0xffL)
                | ((bytes[offset + 1] & 0xffL) << 8)
                | ((bytes[offset + 2] & 0xffL) << 16)
                | ((bytes[offset + 3] & 0xffL) << 24);
    }

    public static long directoryBytes(File root) {
        if (root == null || !root.exists()) return 0L;
        java.util.ArrayDeque<File> pending = new java.util.ArrayDeque<>();
        java.util.HashSet<String> visited = new java.util.HashSet<>();
        pending.add(root);
        long total = 0L;
        while (!pending.isEmpty()) {
            File current = pending.removeLast();
            try {
                String canonical = current.getCanonicalPath();
                if (!visited.add(canonical)) continue;
            } catch (java.io.IOException ignored) { continue; }
            if (current.isFile()) {
                long length = current.length();
                total = Long.MAX_VALUE - total < length ? Long.MAX_VALUE : total + length;
            } else if (current.isDirectory()) {
                File[] children;
                try { children = current.listFiles(); }
                catch (SecurityException denied) { children = null; }
                if (children != null) for (File child : children) pending.addLast(child);
            }
        }
        return total;
    }

    public static String formatDuration(int seconds) {
        int safe = Math.max(0, seconds);
        return String.format(Locale.getDefault(), "%d:%02d", safe / 60, safe % 60);
    }

    public static String formatFileSize(long bytes) {
        if (bytes <= 0L) return "Файл";
        double kb = bytes / 1024.0;
        return kb < 1024.0
                ? String.format(Locale.getDefault(), "%.0f КБ", kb)
                : String.format(Locale.getDefault(), "%.1f МБ", kb / 1024.0);
    }

    public static void openDownloadedMedia(Context context, String path, String mimeType) {
        openDownloadedMedia(context, path, mimeType,
                java.util.Collections.singletonList(path == null ? "" : path), 0);
    }

    public static void openDownloadedMedia(Context context, String path, String mimeType,
                                           java.util.List<String> photoPaths, int initialPhotoIndex) {
        if (path == null || path.isEmpty()) {
            Toast.makeText(context, "Файл ещё загружается", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            File file = new File(path);
            require(file.isFile(), "Файл ещё не загружен");
            String mime = mimeType == null ? "" : mimeType.toLowerCase(Locale.US);
            String name = file.getName().toLowerCase(Locale.US);
            if (mime.startsWith("image/") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                    || name.endsWith(".png") || name.endsWith(".webp")) {
                java.util.List<String> gallery = photoPaths == null || photoPaths.isEmpty()
                        ? java.util.Collections.singletonList(file.getAbsolutePath()) : photoPaths;
                int galleryIndex = Math.max(0, Math.min(initialPhotoIndex, gallery.size() - 1));
                NativePhotoGalleryDialog.show(context, gallery, galleryIndex);
                return;
            }
            if (mime.startsWith("video/") || name.endsWith(".mp4") || name.endsWith(".m4v")
                    || name.endsWith(".3gp") || name.endsWith(".mkv") || name.endsWith(".webm")) {
                NativeVideoViewerDialog.show(context, file.getAbsolutePath());
                return;
            }
            Uri uri = FileProvider.getUriForFile(context,
                    context.getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeType == null || mimeType.isEmpty() ? "*/*" : mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(intent);
        } catch (Exception error) {
            String message = error.getMessage() == null
                    ? "нет подходящего приложения" : error.getMessage();
            Toast.makeText(context, "Не удалось открыть файл: " + message, Toast.LENGTH_LONG).show();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
