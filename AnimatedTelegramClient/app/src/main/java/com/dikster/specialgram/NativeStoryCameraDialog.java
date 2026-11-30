package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.MeteringPointFactory;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Full-screen in-app CameraX capture surface for Telegram stories. */
public final class NativeStoryCameraDialog {
    public interface Callback {
        void onCaptured(File file, boolean video);
        void onError(String message);
    }

    private final Activity activity;
    private final boolean videoMode;
    private final Callback callback;
    private final Dialog dialog;
    private final PreviewView previewView;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();
    private final TextView flashButton, lensButton, shutter, timer, zoomLabel;
    private final SeekBar zoom;
    private ProcessCameraProvider provider;
    private Camera camera;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private File outputFile;
    private boolean frontCamera;
    private int flashMode;
    private boolean completed,dismissing;
    private long recordingStarted;
    private final Runnable durationTick = new Runnable() {
        @Override public void run() {
            if (recording == null || !dialog.isShowing()) return;
            long seconds = (System.currentTimeMillis() - recordingStarted) / 1000L;
            timer.setText(String.format(java.util.Locale.US, "%d:%02d", seconds / 60, seconds % 60));
            if (seconds >= 60L) stopRecording();
            else main.postDelayed(this, 200L);
        }
    };

    private NativeStoryCameraDialog(Activity activity, boolean videoMode, int accent, Callback callback) {
        this.activity = activity;
        this.videoMode = videoMode;
        this.callback = callback;
        dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(Color.BLACK);
        previewView = new PreviewView(activity);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(12), dp(18), dp(8));
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setBackgroundColor(0x55000000);
        TextView close = button("×", 32);
        top.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        close.setOnClickListener(v -> cancel());
        timer = text("00:00", 16, Color.WHITE, true);
        timer.setGravity(Gravity.CENTER);
        top.addView(timer, new LinearLayout.LayoutParams(0, dp(48), 1f));
        flashButton = button("⚡", 23);
        top.addView(flashButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        flashButton.setOnClickListener(v -> cycleFlash());
        lensButton = button("↺", 27);
        top.addView(lensButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        lensButton.setOnClickListener(v -> switchCamera());
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(-1, dp(68), Gravity.TOP);
        root.addView(top, topParams);

        LinearLayout bottom = new LinearLayout(activity);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(24), dp(14), dp(24), dp(30));
        bottom.setBackgroundColor(0x55000000);
        LinearLayout zoomRow = new LinearLayout(activity);
        zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        zoomLabel = text("1.0×", 13, Color.WHITE, true);
        zoomRow.addView(zoomLabel, new LinearLayout.LayoutParams(dp(48), dp(32)));
        zoom = new SeekBar(activity);
        zoom.setMax(100);
        zoom.setProgress(0);
        zoomRow.addView(zoom, new LinearLayout.LayoutParams(0, dp(38), 1f));
        bottom.addView(zoomRow, new LinearLayout.LayoutParams(-1, dp(42)));
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) setZoom(value / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });

        LinearLayout controls = new LinearLayout(activity);
        controls.setGravity(Gravity.CENTER);
        shutter = button(videoMode ? "●" : "●", 38);
        shutter.setTextColor(videoMode ? 0xFFFF4B55 : Color.WHITE);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0x22000000);
        ring.setStroke(dp(5), 0xFFFFFFFF);
        shutter.setBackground(ring);
        LinearLayout.LayoutParams shutterParams = new LinearLayout.LayoutParams(dp(76), dp(76));
        controls.addView(shutter, shutterParams);
        shutter.setOnClickListener(v -> {
            if (videoMode) {
                if (recording == null) startRecording(); else stopRecording();
            } else takePhoto();
        });
        bottom.addView(controls, new LinearLayout.LayoutParams(-1, dp(92)));
        TextView hint = text(videoMode ? "Нажмите, чтобы начать запись · до 60 секунд"
                : "Снимок будет открыт в редакторе истории", 12, 0xFFE0E0E0, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, dp(28));
        hintParams.topMargin = dp(4);
        bottom.addView(hint, hintParams);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, dp(190), Gravity.BOTTOM));

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.black);
            window.setLayout(-1, -1);
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        dialog.setOnCancelListener(d -> release());
        dialog.setOnKeyListener((d,key,event)->{
            if(key==android.view.KeyEvent.KEYCODE_BACK){
                if(event.getAction()==android.view.KeyEvent.ACTION_UP)cancel();
                return true;
            }
            return false;
        });
        dialog.setOnDismissListener(d -> release());
        installGestures();
    }

    public static void show(Activity activity, boolean videoMode, int accent, Callback callback) {
        if (activity == null || activity.isFinishing() || callback == null) return;
        NativeStoryCameraDialog camera = new NativeStoryCameraDialog(activity, videoMode, accent, callback);
        camera.dialog.show();
        Window window = camera.dialog.getWindow();
        if (window != null) {
            window.setLayout(-1, -1);
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(window.getDecorView());
        }
        camera.startCamera();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(activity);
        future.addListener(() -> {
            try {
                provider = future.get();
                bindCamera();
            } catch (Exception error) {
                fail("Не удалось запустить камеру: " + message(error));
            }
        }, ContextCompat.getMainExecutor(activity));
    }

    private void bindCamera() {
        if (provider == null || !dialog.isShowing()) return;
        try {
            provider.unbindAll();
            Preview preview = new Preview.Builder().build();
            preview.setSurfaceProvider(previewView.getSurfaceProvider());
            CameraSelector selector = new CameraSelector.Builder()
                    .requireLensFacing(frontCamera ? CameraSelector.LENS_FACING_FRONT
                            : CameraSelector.LENS_FACING_BACK).build();
            if (videoMode) {
                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.HD,
                                androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                        .build();
                videoCapture = VideoCapture.withOutput(recorder);
                camera = provider.bindToLifecycle((androidx.lifecycle.LifecycleOwner) activity,
                        selector, preview, videoCapture);
            } else {
                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setJpegQuality(95).build();
                imageCapture.setFlashMode(flashMode == 1 ? ImageCapture.FLASH_MODE_ON
                        : flashMode == 2 ? ImageCapture.FLASH_MODE_AUTO : ImageCapture.FLASH_MODE_OFF);
                camera = provider.bindToLifecycle((androidx.lifecycle.LifecycleOwner) activity,
                        selector, preview, imageCapture);
            }
            zoom.setProgress(0);
            zoomLabel.setText("1.0×");
            flashButton.setAlpha(camera.getCameraInfo().hasFlashUnit() ? 1f : .4f);
        } catch (Exception error) {
            fail("Камера недоступна: " + message(error));
        }
    }

    private void takePhoto() {
        if (imageCapture == null || recording != null) return;
        try {
            outputFile = File.createTempFile("specialgram_story_camera_", ".jpg", activity.getCacheDir());
            ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(outputFile).build();
            shutter.setEnabled(false);
            imageCapture.takePicture(options, cameraExecutor, new ImageCapture.OnImageSavedCallback() {
                @Override public void onImageSaved(ImageCapture.OutputFileResults result) {
                    main.post(() -> finishCapture(outputFile, false));
                }
                @Override public void onError(ImageCaptureException error) {
                    main.post(() -> fail("Не удалось сделать снимок: " + message(error)));
                }
            });
        } catch (Exception error) {
            fail("Не удалось сохранить снимок: " + message(error));
        }
    }

    private void startRecording() {
        if (videoCapture == null || recording != null) return;
        try {
            outputFile = File.createTempFile("specialgram_story_camera_", ".mp4", activity.getCacheDir());
            FileOutputOptions options = new FileOutputOptions.Builder(outputFile).build();
            androidx.camera.video.PendingRecording pending = videoCapture.getOutput()
                    .prepareRecording(activity, options);
            if (ContextCompat.checkSelfPermission(activity, android.Manifest.permission.RECORD_AUDIO)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                pending = pending.withAudioEnabled();
            }
            recording = pending.start(ContextCompat.getMainExecutor(activity), event -> {
                if (event instanceof VideoRecordEvent.Start) {
                    recordingStarted = System.currentTimeMillis();
                    timer.setVisibility(View.VISIBLE);
                    shutter.setText("■");
                    shutter.setTextSize(26);
                    shutter.setBackground(round(0xFFFF4B55, dp(18)));
                    main.removeCallbacks(durationTick);
                    main.post(durationTick);
                } else if (event instanceof VideoRecordEvent.Finalize) {
                    VideoRecordEvent.Finalize finalized = (VideoRecordEvent.Finalize) event;
                    recording = null;
                    main.removeCallbacks(durationTick);
                    if (finalized.hasError()) {
                        fail("Не удалось завершить запись видео (код " + finalized.getError() + ")");
                    } else {
                        finishCapture(outputFile, true);
                    }
                }
            });
        } catch (Exception error) {
            fail("Не удалось начать запись: " + message(error));
        }
    }

    private void stopRecording() {
        if (recording == null) return;
        main.removeCallbacks(durationTick);
        Recording active = recording;
        recording = null;
        active.stop();
        shutter.setEnabled(false);
    }

    private void finishCapture(File file, boolean video) {
        if (completed) return;
        if (file == null || !file.isFile() || file.length() <= 0L) {
            fail("Камера не сохранила файл");
            return;
        }
        completed = true;
        dismissAnimated(()->{
            if (!cameraExecutor.isShutdown()) cameraExecutor.shutdown();
            if (callback != null) callback.onCaptured(file, video);
        });
    }

    private void cycleFlash() {
        flashMode = (flashMode + 1) % 3;
        flashButton.setText(flashMode == 0 ? "⚡" : flashMode == 1 ? "⚡" : "⚡A");
        if (imageCapture != null) {
            imageCapture.setFlashMode(flashMode == 1 ? ImageCapture.FLASH_MODE_ON
                    : flashMode == 2 ? ImageCapture.FLASH_MODE_AUTO : ImageCapture.FLASH_MODE_OFF);
        }
        if (videoMode && camera != null && camera.getCameraInfo().hasFlashUnit()) {
            camera.getCameraControl().enableTorch(flashMode == 1);
        }
    }

    private void switchCamera() {
        if (recording != null || provider == null) return;
        boolean nextFront = !frontCamera;
        CameraSelector next = new CameraSelector.Builder()
                .requireLensFacing(nextFront ? CameraSelector.LENS_FACING_FRONT
                        : CameraSelector.LENS_FACING_BACK).build();
        try {
            if (!provider.hasCamera(next)) {
                Toast.makeText(activity, "Эта камера недоступна на устройстве", Toast.LENGTH_SHORT).show();
                return;
            }
            frontCamera = nextFront;
            bindCamera();
        } catch (Exception error) {
            Toast.makeText(activity, "Не удалось переключить камеру", Toast.LENGTH_SHORT).show();
        }
    }

    private void setZoom(float fraction) {
        if (camera == null) return;
        androidx.camera.core.ZoomState state = camera.getCameraInfo().getZoomState().getValue();
        if (state == null) return;
        float ratio = state.getMinZoomRatio()
                + (state.getMaxZoomRatio() - state.getMinZoomRatio()) * Math.max(0f, Math.min(1f, fraction));
        camera.getCameraControl().setZoomRatio(ratio);
        zoomLabel.setText(String.format(java.util.Locale.US, "%.1f×", ratio));
    }

    private void installGestures() {
        ScaleGestureDetector scale = new ScaleGestureDetector(activity,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(ScaleGestureDetector detector) {
                        if (camera == null) return false;
                        androidx.camera.core.ZoomState state = camera.getCameraInfo().getZoomState().getValue();
                        if (state == null) return false;
                        float next = Math.max(state.getMinZoomRatio(), Math.min(state.getMaxZoomRatio(),
                                state.getZoomRatio() * detector.getScaleFactor()));
                        camera.getCameraControl().setZoomRatio(next);
                        float fraction = (next - state.getMinZoomRatio())
                                / Math.max(.01f, state.getMaxZoomRatio() - state.getMinZoomRatio());
                        zoom.setProgress(Math.round(fraction * 100f));
                        zoomLabel.setText(String.format(java.util.Locale.US, "%.1f×", next));
                        return true;
                    }
                });
        previewView.setOnTouchListener((view, event) -> {
            scale.onTouchEvent(event);
            if (event.getAction() == MotionEvent.ACTION_UP && !scale.isInProgress() && camera != null) {
                MeteringPointFactory factory = previewView.getMeteringPointFactory();
                FocusMeteringAction action = new FocusMeteringAction.Builder(
                        factory.createPoint(event.getX(), event.getY()), FocusMeteringAction.FLAG_AF)
                        .setAutoCancelDuration(3, TimeUnit.SECONDS).build();
                camera.getCameraControl().startFocusAndMetering(action);
            }
            return true;
        });
    }

    private void fail(String error) {
        if (completed) return;
        completed = true;
        if (recording != null) {
            Recording active = recording;
            recording = null;
            try { active.stop(); } catch (Exception ignored) { }
        }
        if (outputFile != null) outputFile.delete();
        dismissAnimated(()->{if (callback != null) callback.onError(error);});
    }

    private void cancel() {
        if(completed)return;
        completed = true;
        if (recording != null) {
            Recording active = recording;
            recording = null;
            try { active.stop(); } catch (Exception ignored) { }
        }
        if (outputFile != null) outputFile.delete();
        dismissAnimated(null);
    }

    private void dismissAnimated(Runnable completion){
        if(dismissing)return;
        dismissing=true;
        release();
        Window window=dialog.getWindow();
        View decor=window==null?null:window.getDecorView();
        if(decor==null){
            dialog.dismiss();
            if(completion!=null)completion.run();
            return;
        }
        decor.animate().cancel();
        decor.animate().alpha(0f).setDuration(135L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(()->{
                    dialog.dismiss();
                    if(completion!=null)completion.run();
                }).start();
    }

    private void release() {
        main.removeCallbacks(durationTick);
        if (recording != null) {
            Recording active = recording;
            recording = null;
            try { active.stop(); } catch (Exception ignored) { }
        }
        if (provider != null) provider.unbindAll();
        if (!cameraExecutor.isShutdown()) cameraExecutor.shutdown();
        if (!completed && outputFile != null) outputFile.delete();
    }

    private TextView button(String value, int size) {
        TextView view = text(value, size, Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(SpecialgramUi.ripple(activity, 0x33444444, 0x00000000, dp(30)));
        view.setClickable(true);
        return view;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setIncludeFontPadding(false);
        if (bold) view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static String message(Throwable error) {
        return error == null || error.getMessage() == null ? "неизвестная ошибка" : error.getMessage();
    }
}
