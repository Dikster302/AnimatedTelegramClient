package com.dikster.specialgram;

import android.content.Context;
import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import com.airbnb.lottie.LottieAnimationView;
import com.airbnb.lottie.LottieCompositionFactory;
import com.airbnb.lottie.LottieDrawable;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/** Plays Telegram's gzipped TGS/Lottie sticker format. */
public final class NativeTgsStickerView extends LottieAnimationView {
    private static final ExecutorService LOADER = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private volatile boolean stopped;
    private volatile boolean ready;
    private volatile boolean attached;
    private volatile boolean playbackEnabled = true;

    public NativeTgsStickerView(Context context, String path) {
        super(context);
        setRepeatCount(LottieDrawable.INFINITE);
        setRepeatMode(ValueAnimator.RESTART);
        setSpeed(1f);
        setScaleType(ScaleType.FIT_CENTER);
        setContentDescription("Анимированный стикер");
        load(path);
    }

    private void load(String path) {
        if (path == null || path.trim().isEmpty()) return;
        LOADER.execute(() -> {
            String json;
            File source = new File(path);
            if (!source.isFile() || source.length() < 18L || source.length() > 64L * 1024L) return;
            try (FileInputStream raw = new FileInputStream(source)) {
                if (raw.read() != 0x1f || raw.read() != 0x8b) return;
            } catch (Exception error) {
                return;
            }
            try (InputStream input = new GZIPInputStream(new FileInputStream(source));
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                int total = 0;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > 2 * 1024 * 1024)
                        throw new IllegalArgumentException("TGS sticker is too large");
                    output.write(buffer, 0, count);
                }
                json = output.toString("UTF-8");
            } catch (Exception error) {
                return;
            }
            LottieCompositionFactory.fromJsonString(json, path)
                    .addListener(composition -> MAIN.post(() -> {
                        if (stopped) return;
                        setComposition(composition);
                        ready = true;
                        updatePlaybackState();
                    }))
                    .addFailureListener(error -> { });
        });
    }

    public void setPlaybackEnabled(boolean enabled) {
        playbackEnabled = enabled;
        updatePlaybackState();
    }

    private void updatePlaybackState() {
        if (stopped || !attached || !ready || !playbackEnabled) {
            pauseAnimation();
            return;
        }
        resumeAnimation();
    }

    public void stop() {
        stopped = true;
        cancelAnimation();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        updatePlaybackState();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        pauseAnimation();
        super.onDetachedFromWindow();
    }
}
