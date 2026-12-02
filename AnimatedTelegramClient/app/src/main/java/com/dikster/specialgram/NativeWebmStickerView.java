package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;
import java.io.File;

/** Muted, transparent, looping renderer for Telegram's animated WebM stickers. */
public final class NativeWebmStickerView extends FrameLayout {
    private final String path;
    private final TextureView texture;
    private Surface surface;
    private MediaPlayer player;
    private boolean attached;
    private boolean playbackEnabled = true;
    private boolean stopped;
    private int videoWidth;
    private int videoHeight;

    public NativeWebmStickerView(Context context, String path) {
        super(context);
        this.path = path == null ? "" : path;
        setBackgroundColor(Color.TRANSPARENT);
        setClipToPadding(false);
        setClipChildren(false);
        texture = new TextureView(context);
        texture.setOpaque(false);
        texture.setBackgroundColor(Color.TRANSPARENT);
        texture.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture value, int width, int height) {
                updateTransform();
                startPlayback(value);
            }

            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture value, int width, int height) {
                updateTransform();
            }

            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture value) {
                releasePlayer();
                return true;
            }

            @Override public void onSurfaceTextureUpdated(SurfaceTexture value) { }
        });
        addView(texture, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setContentDescription("Анимированный стикер");
    }

    public void setPlaybackEnabled(boolean enabled) {
        playbackEnabled = enabled;
        if (!enabled) {
            releasePlayer();
        } else if (attached && texture.isAvailable()) {
            startPlayback(texture.getSurfaceTexture());
        }
    }

    public void stop() {
        stopped = true;
        releasePlayer();
    }

    private void startPlayback(SurfaceTexture surfaceTexture) {
        if (stopped || !playbackEnabled || !attached || player != null
                || surfaceTexture == null || path.isEmpty() || !new File(path).isFile()) return;

        MediaPlayer candidate = new MediaPlayer();
        Surface candidateSurface = new Surface(surfaceTexture);
        player = candidate;
        surface = candidateSurface;
        try {
            candidate.setSurface(candidateSurface);
            candidate.setDataSource(path);
            candidate.setLooping(true);
            candidate.setVolume(0f, 0f);
            candidate.setOnVideoSizeChangedListener((mp, width, height) -> {
                if (player != mp) return;
                videoWidth = width;
                videoHeight = height;
                updateTransform();
            });
            candidate.setOnPreparedListener(mp -> {
                if (player != mp || stopped || !attached || !playbackEnabled) {
                    if (player == mp) releasePlayer();
                    return;
                }
                try {
                    mp.setVolume(0f, 0f);
                    mp.start();
                } catch (RuntimeException error) {
                    if (player == mp) releasePlayer();
                }
            });
            candidate.setOnErrorListener((mp, what, extra) -> {
                if (player == mp) releasePlayer();
                return true;
            });
            candidate.prepareAsync();
        } catch (Exception error) {
            if (player == candidate) releasePlayer();
        }
    }

    private void updateTransform() {
        if (videoWidth <= 0 || videoHeight <= 0 || texture.getWidth() <= 0 || texture.getHeight() <= 0) return;
        RectF source = new RectF(0f, 0f, videoWidth, videoHeight);
        RectF destination = new RectF(0f, 0f, texture.getWidth(), texture.getHeight());
        Matrix transform = new Matrix();
        transform.setRectToRect(source, destination, Matrix.ScaleToFit.CENTER);
        texture.setTransform(transform);
    }

    private void releasePlayer() {
        MediaPlayer oldPlayer = player;
        player = null;
        if (oldPlayer != null) {
            try { oldPlayer.setOnPreparedListener(null); } catch (RuntimeException ignored) { }
            try { oldPlayer.setOnVideoSizeChangedListener(null); } catch (RuntimeException ignored) { }
            try { oldPlayer.setOnErrorListener(null); } catch (RuntimeException ignored) { }
            try { oldPlayer.stop(); } catch (RuntimeException ignored) { }
            try { oldPlayer.reset(); } catch (RuntimeException ignored) { }
            try { oldPlayer.release(); } catch (RuntimeException ignored) { }
        }
        Surface oldSurface = surface;
        surface = null;
        if (oldSurface != null) {
            try { oldSurface.release(); } catch (RuntimeException ignored) { }
        }
        videoWidth = 0;
        videoHeight = 0;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        if (texture.isAvailable()) startPlayback(texture.getSurfaceTexture());
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        releasePlayer();
        super.onDetachedFromWindow();
    }
}
