package com.dikster.specialgram;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.camera.core.CameraSelector;
import androidx.camera.core.Camera;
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
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleRegistry;

import com.google.common.util.concurrent.ListenableFuture;
import java.io.File;

/** In-chat, press-and-hold video-note recorder with a circular live preview. */
public final class NativeVideoNoteRecorderDialog {
    public interface Listener { void onRecorded(File file); void onError(String message); }

    private NativeVideoNoteRecorderDialog() {}

    public static void show(Activity activity, int accent, Listener listener) {
        show(activity,accent,listener,false);
    }

    /** Starts capture as soon as the camera is ready after a composer long press. */
    public static void show(Activity activity,int accent,Listener listener,boolean startImmediately) {
        if(activity==null||activity.isFinishing()||activity.isDestroyed()){
            if(listener!=null)listener.onError("Не удалось открыть камеру");
            return;
        }
        Session session=null;
        try{
            session=new Session(activity,accent,listener,startImmediately);
            session.show();
        }catch(Exception error){
            String detail=error.getMessage();
            String message="Не удалось открыть видеокружок"
                    +(detail==null||detail.trim().isEmpty()?"":": "+detail);
            if(session!=null)session.fail(message);
            else if(listener!=null)listener.onError(message);
        }
    }

    private static final class Session implements LifecycleOwner {
        private final Activity activity;
        private final int accent;
        private final Listener listener;
        private final Dialog dialog;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final LifecycleRegistry lifecycle = new LifecycleRegistry(this);
        private final PreviewView previewView;
        private final FrameLayout previewHolder;
        private final VideoView videoPreview;
        private final ProgressRing progressRing;
        private final TextView holdButton, hint, timer, close, switchCamera, torchButton, pauseButton, sendButton, discardButton;
        private final LinearLayout controls;
        private final boolean startImmediately;
        private final File output;
        private ProcessCameraProvider cameraProvider;
        private Camera camera;
        private boolean frontCamera=true, torchEnabled;
        private float previousScreenBrightness=WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        private boolean screenBrightnessSaved;
        private Application.ActivityLifecycleCallbacks activityCallbacks;
        private Recording recording;
        private boolean cameraReady, recordingStarted, stopping, cancelled, completed, sendCallbackDelivered, locked, gestureMoved, cancelArmed, autoStartRequested;
        private boolean cameraSwitchAnimating;
        private boolean zoomGestureActive, zoomedGesture;
        private ValueAnimator zoomResetAnimator;
        private boolean paused, previewMode, previewMuted;
        private MediaPlayer previewMediaPlayer;
        private float gestureStartX, gestureStartY;
        private long startedAt, pausedTotalMs, pauseStartedAt, lastDisplayedTenths=-1L;

        Session(Activity activity, int accent, Listener listener,boolean startImmediately) {
            this.activity=activity; this.accent=accent; this.listener=listener;this.startImmediately=startImmediately;autoStartRequested=startImmediately;
            dialog=new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            output=new File(activity.getCacheDir(),"specialgram_note_"+System.currentTimeMillis()+".mp4");
            LinearLayout panel=new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setGravity(Gravity.CENTER_HORIZONTAL);
            panel.setPadding(dp(12),dp(18),dp(12),dp(22));
            panel.setBackground(round(0xF20F1115,dp(28)));

            FrameLayout top=new FrameLayout(activity);
            close=new TextView(activity);close.setText("✕");close.setTextColor(Color.WHITE);
            close.setTextSize(20);close.setGravity(Gravity.CENTER);close.setBackground(ripple(0x33333333));
            FrameLayout.LayoutParams closeLp=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.END|Gravity.TOP);
            top.addView(close,closeLp);
            close.setOnClickListener(v->cancel());
            switchCamera=new TextView(activity);switchCamera.setText("↻");switchCamera.setTextColor(Color.WHITE);
            switchCamera.setTextSize(25);switchCamera.setGravity(Gravity.CENTER);
            switchCamera.setBackground(ripple(0x33333333));
            top.addView(switchCamera,new FrameLayout.LayoutParams(dp(48),dp(44),Gravity.START|Gravity.TOP));
            switchCamera.setContentDescription("Переключить камеру");
            switchCamera.setOnClickListener(v->toggleCamera());
            torchButton=new TextView(activity);torchButton.setText("⚡");torchButton.setTextColor(Color.WHITE);
            torchButton.setTextSize(20);torchButton.setGravity(Gravity.CENTER);
            torchButton.setBackground(ripple(0x33333333));torchButton.setVisibility(View.GONE);
            top.addView(torchButton,new FrameLayout.LayoutParams(dp(48),dp(44),Gravity.CENTER_HORIZONTAL|Gravity.TOP));
            torchButton.setContentDescription("Включить вспышку");
            torchButton.setOnClickListener(v->{if(previewMode)togglePreviewMute();else toggleTorch();});
            panel.addView(top,new LinearLayout.LayoutParams(-1,dp(46)));

            previewHolder=new FrameLayout(activity);
            previewView=new PreviewView(activity);
            previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
            previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
            previewView.setBackground(round(Color.BLACK,dp(160)));
            previewView.setClipToOutline(true);
            previewView.setOutlineProvider(new ViewOutlineProvider(){
                @Override public void getOutline(View view, Outline outline){
                    outline.setOval(0,0,view.getWidth(),view.getHeight());
                }
            });
            previewHolder.addView(previewView,new FrameLayout.LayoutParams(-1,-1));
            videoPreview=new VideoView(activity);
            videoPreview.setVisibility(View.GONE);
            videoPreview.setBackground(round(Color.BLACK,dp(160)));
            videoPreview.setClipToOutline(true);
            videoPreview.setOutlineProvider(new ViewOutlineProvider(){
                @Override public void getOutline(View view,Outline outline){
                    outline.setOval(0,0,view.getWidth(),view.getHeight());
                }
            });
            previewHolder.addView(videoPreview,new FrameLayout.LayoutParams(-1,-1));
            progressRing=new ProgressRing(activity,accent);
            progressRing.setVisibility(View.GONE);
            previewHolder.addView(progressRing,new FrameLayout.LayoutParams(-1,-1));
            int screenWidthDp=Math.round(activity.getResources().getDisplayMetrics().widthPixels
                    /activity.getResources().getDisplayMetrics().density);
            int previewSize=Math.min(360,Math.max(280,screenWidthDp-36));
            LinearLayout.LayoutParams previewLp=new LinearLayout.LayoutParams(dp(previewSize),dp(previewSize));
            previewLp.topMargin=dp(12);
            panel.addView(previewHolder,previewLp);
            ScaleGestureDetector zoomGesture=new ScaleGestureDetector(activity,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                @Override public boolean onScaleBegin(ScaleGestureDetector detector){
                    zoomGestureActive=true;zoomedGesture=true;return true;
                }
                @Override public boolean onScale(ScaleGestureDetector detector){
                    if(camera==null)return false;
                    androidx.lifecycle.LiveData<androidx.camera.core.ZoomState> state=
                            camera.getCameraInfo().getZoomState();
                    androidx.camera.core.ZoomState zoom=state.getValue();
                    if(zoom==null)return false;
                    float ratio=Math.max(zoom.getMinZoomRatio(),
                            Math.min(zoom.getMaxZoomRatio(),zoom.getZoomRatio()*detector.getScaleFactor()));
                    camera.getCameraControl().setZoomRatio(ratio);
                    return true;
                }
                @Override public void onScaleEnd(ScaleGestureDetector detector){
                    zoomGestureActive=false;
                    animateZoomReset();
                }
            });
            previewView.setOnTouchListener((view,event)->{
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                    zoomedGesture=false;
                    if(zoomResetAnimator!=null)zoomResetAnimator.cancel();
                }
                zoomGesture.onTouchEvent(event);
                if(event.getActionMasked()==MotionEvent.ACTION_UP&&!zoomedGesture
                        &&!zoomGestureActive&&!zoomGesture.isInProgress()&&camera!=null){
                    try{
                        androidx.camera.core.MeteringPoint point=previewView.getMeteringPointFactory()
                                .createPoint(event.getX(),event.getY());
                        camera.getCameraControl().startFocusAndMetering(
                                new androidx.camera.core.FocusMeteringAction.Builder(point).build());
                        previewView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    }catch(RuntimeException ignored){}
                }
                return true;
            });

            timer=new TextView(activity);timer.setText("00:00");timer.setTextColor(Color.WHITE);
            timer.setTextSize(15);timer.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams timerLp=new LinearLayout.LayoutParams(-1,dp(34));
            timerLp.topMargin=dp(8);panel.addView(timer,timerLp);

            hint=new TextView(activity);hint.setText("Удерживайте для записи · свайп вверх — закрепить");
            hint.setTextColor(0xFFCED3DA);hint.setTextSize(13);hint.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams hintLp=new LinearLayout.LayoutParams(-1,dp(42));
            panel.addView(hint,hintLp);

            holdButton=new TextView(activity);holdButton.setText("●");holdButton.setTextSize(30);
            holdButton.setTextColor(Color.WHITE);holdButton.setGravity(Gravity.CENTER);
            holdButton.setBackground(round(accent,dp(40)));
            holdButton.setContentDescription("Удерживайте для записи видеокружка");
            LinearLayout.LayoutParams buttonLp=new LinearLayout.LayoutParams(dp(76),dp(76));
            buttonLp.topMargin=dp(8);panel.addView(holdButton,buttonLp);
            controls=new LinearLayout(activity);
            controls.setGravity(Gravity.CENTER);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setVisibility(View.GONE);
            pauseButton=new TextView(activity);pauseButton.setText("Ⅱ");pauseButton.setTextSize(23);
            pauseButton.setTextColor(Color.WHITE);pauseButton.setGravity(Gravity.CENTER);
            pauseButton.setBackground(ripple(0x33333333));pauseButton.setContentDescription("Пауза записи");
            LinearLayout.LayoutParams pauseLp=new LinearLayout.LayoutParams(dp(56),dp(48));
            pauseLp.rightMargin=dp(12);controls.addView(pauseButton,pauseLp);
            sendButton=new TextView(activity);sendButton.setText("Готово");sendButton.setTextSize(15);
            sendButton.setTextColor(Color.WHITE);sendButton.setGravity(Gravity.CENTER);
            sendButton.setPadding(dp(18),0,dp(18),0);sendButton.setBackground(round(accent,dp(24)));
            sendButton.setContentDescription("Завершить запись");
            controls.addView(sendButton,new LinearLayout.LayoutParams(dp(112),dp(48)));
            discardButton=new TextView(activity);discardButton.setText("Удалить");
            discardButton.setTextSize(13);discardButton.setTextColor(0xFFFF8A80);
            discardButton.setGravity(Gravity.CENTER);
            discardButton.setBackground(ripple(0x22FF5252));
            discardButton.setContentDescription("Удалить видеозапись");
            LinearLayout.LayoutParams discardLp=new LinearLayout.LayoutParams(dp(76),dp(48));
            discardLp.leftMargin=dp(8);controls.addView(discardButton,discardLp);
            LinearLayout.LayoutParams controlsLp=new LinearLayout.LayoutParams(-1,dp(52));
            controlsLp.topMargin=dp(8);panel.addView(controls,controlsLp);
            pauseButton.setOnClickListener(v->togglePauseOrPreview());
            discardButton.setOnClickListener(v->cancel());
            sendButton.setOnClickListener(v->{
                if(previewMode)sendPreview();
                else stopRecording(false);
            });
            holdButton.setOnTouchListener((v,event)->{
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        gestureStartX=event.getRawX();gestureStartY=event.getRawY();
                        gestureMoved=false;cancelArmed=false;
                        if(locked||previewMode)return true;
                        startRecording();
                        holdButton.animate().scaleX(.90f).scaleY(.90f).setDuration(90L).withLayer().start();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if(recording!=null&&!locked){
                            float dx=event.getRawX()-gestureStartX;
                            float dy=event.getRawY()-gestureStartY;
                            if(dx < -dp(92)&&-dx>Math.abs(dy)*1.15f){
                                if(!cancelArmed)holdButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                                gestureMoved=true;cancelArmed=true;
                                hint.setText("Отпустите, чтобы отменить");
                                holdButton.setText("×");holdButton.setAlpha(.55f);
                            }else if(dy < -dp(92)&&-dy>Math.abs(dx)*1.15f){
                                gestureMoved=true;cancelArmed=false;locked=true;
                                holdButton.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                                hint.setText("Запись закреплена · можно поставить на паузу");
                                holdButton.setAlpha(1f);
                                holdButton.setVisibility(View.GONE);
                                pauseButton.setVisibility(View.VISIBLE);
                                sendButton.setVisibility(View.VISIBLE);
                                sendButton.setText("Готово");
                                controls.setVisibility(View.VISIBLE);
                                controls.setAlpha(0f);controls.setTranslationY(dp(12));
                                controls.animate().alpha(1f).translationY(0f).setDuration(180L).withLayer().start();
                            }else{
                                cancelArmed=false;
                                if(gestureMoved){
                                    gestureMoved=false;
                                    hint.setText("Идёт запись · ← отмена · ↑ закрепить");
                                    holdButton.setText("■");holdButton.setAlpha(1f);
                                }
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        holdButton.animate().scaleX(1f).scaleY(1f).setDuration(100L).withLayer().start();
                        if(locked)return true;
                        float dx=event.getRawX()-gestureStartX;
                        float dy=event.getRawY()-gestureStartY;
                        if(cancelArmed||(dx < -dp(92)&&-dx>Math.abs(dy)*1.15f)){
                            cancel();
                        }else stopRecording(false);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        holdButton.animate().scaleX(1f).scaleY(1f).setDuration(100L).withLayer().start();
                        if(!locked)cancel();
                        return true;
                    default:return true;
                }
            });
            dialog.setContentView(panel);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(false);
            dialog.setOnDismissListener(ignored->{
                if(completed&&!cancelled&&!sendCallbackDelivered){
                    finishPreviewSend();
                }else if(!completed&&!cancelled){
                    cancelled=true;
                    stopRecording(true);
                    if(recording==null)shutdown();
                }
            });
            Window window=dialog.getWindow();
            if(window!=null){
                window.setBackgroundDrawableResource(android.R.color.transparent);
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams params=window.getAttributes();
                params.dimAmount=.16f;params.width=WindowManager.LayoutParams.MATCH_PARENT;
                params.height=WindowManager.LayoutParams.MATCH_PARENT;params.gravity=Gravity.CENTER;
                window.setAttributes(params);
            }
        }

        @Override public Lifecycle getLifecycle(){return lifecycle;}

        void show(){
            lifecycle.setCurrentState(Lifecycle.State.CREATED);
            dialog.show();
            lifecycle.setCurrentState(Lifecycle.State.STARTED);
            lifecycle.setCurrentState(Lifecycle.State.RESUMED);
            registerActivityLifecycle();
            Window window=dialog.getWindow();
            if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            View decor=dialog.getWindow()==null?null:dialog.getWindow().getDecorView();
            if(decor!=null){decor.setTranslationY(dp(80));decor.setAlpha(.85f);
                decor.animate().translationY(0f).alpha(1f).setDuration(220L).start();}
            if(startImmediately)hint.setText("Подключаем камеру для видеокружка…");
            initializeCamera();
        }

        private void registerActivityLifecycle(){
            activityCallbacks=new Application.ActivityLifecycleCallbacks(){
                @Override public void onActivityCreated(Activity a,Bundle state){}
                @Override public void onActivityStarted(Activity a){}
                @Override public void onActivityResumed(Activity a){}
                @Override public void onActivityPaused(Activity a){if(a==activity)cancel();}
                @Override public void onActivityStopped(Activity a){}
                @Override public void onActivitySaveInstanceState(Activity a,Bundle state){}
                @Override public void onActivityDestroyed(Activity a){if(a==activity)cancel();}
            };
            activity.getApplication().registerActivityLifecycleCallbacks(activityCallbacks);
        }

        private void initializeCamera(){
            ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(activity);
            future.addListener(()->{
                if(cancelled||!dialog.isShowing())return;
                try{
                    cameraProvider=future.get();
                    Preview preview=new Preview.Builder().build();
                    preview.setSurfaceProvider(previewView.getSurfaceProvider());
                    Recorder recorder=new Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(Quality.SD)).build();
                    VideoCapture<Recorder> capture=VideoCapture.withOutput(recorder);
                    cameraProvider.unbindAll();
                    camera=cameraProvider.bindToLifecycle(this,
                            frontCamera?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,capture);
                    videoCapture=capture;
                    cameraReady=true;
                    updateTorchAvailability();
                    if(autoStartRequested){
                        autoStartRequested=false;
                        startRecording();
                    }else hint.setText("Удерживайте кнопку, чтобы записать кружок");
                }catch(Exception error){fail("Не удалось запустить камеру: "+message(error));}
            },ContextCompat.getMainExecutor(activity));
        }

        private VideoCapture<Recorder> videoCapture;

        private void animateZoomReset(){
            if(camera==null)return;
            androidx.camera.core.ZoomState current=camera.getCameraInfo().getZoomState().getValue();
            if(current==null||current.getZoomRatio()<=1.02f)return;
            if(zoomResetAnimator!=null)zoomResetAnimator.cancel();
            zoomResetAnimator=ValueAnimator.ofFloat(current.getZoomRatio(),1f);
            zoomResetAnimator.setDuration(350L);
            zoomResetAnimator.setInterpolator(new DecelerateInterpolator());
            zoomResetAnimator.addUpdateListener(value->{
                if(camera!=null){
                    try{camera.getCameraControl().setZoomRatio((Float)value.getAnimatedValue());}
                    catch(RuntimeException ignored){}
                }
            });
            zoomResetAnimator.start();
        }

        private void updateTorchAvailability(){
            boolean available=frontCamera||(camera!=null&&camera.getCameraInfo().hasFlashUnit());
            torchButton.setVisibility(available?View.VISIBLE:View.GONE);
            torchButton.setContentDescription(frontCamera
                    ?"Включить подсветку экрана":"Включить вспышку");
            if(!available)torchEnabled=false;
        }

        private void toggleTorch(){
            torchEnabled=!torchEnabled;
            torchButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            try{
                if(frontCamera){
                    Window window=dialog.getWindow();
                    if(window!=null){
                        WindowManager.LayoutParams params=window.getAttributes();
                        if(torchEnabled){
                            if(!screenBrightnessSaved){
                                previousScreenBrightness=params.screenBrightness;
                                screenBrightnessSaved=true;
                            }
                            params.screenBrightness=1f;
                        }else{
                            params.screenBrightness=previousScreenBrightness;
                            screenBrightnessSaved=false;
                        }
                        window.setAttributes(params);
                    }
                }else if(camera!=null&&camera.getCameraInfo().hasFlashUnit()){
                    camera.getCameraControl().enableTorch(torchEnabled);
                }else{torchEnabled=false;return;}
                torchButton.setTextColor(torchEnabled?0xFFFFD54F:Color.WHITE);
                torchButton.setAlpha(torchEnabled?1f:.62f);
                torchButton.setContentDescription(torchEnabled
                        ?"Выключить вспышку":"Включить вспышку");
            }catch(RuntimeException error){torchEnabled=false;}
        }

        private void restoreScreenFlash(){
            if(!screenBrightnessSaved)return;
            try{
                Window window=dialog.getWindow();
                if(window!=null){
                    WindowManager.LayoutParams params=window.getAttributes();
                    params.screenBrightness=previousScreenBrightness;
                    window.setAttributes(params);
                }
            }catch(RuntimeException ignored){}
            screenBrightnessSaved=false;
        }

        private void toggleCamera(){
            if(!cameraReady||recording!=null||cameraProvider==null||cameraSwitchAnimating)return;
            if(torchEnabled){torchEnabled=false;restoreScreenFlash();torchButton.setTextColor(Color.WHITE);}
            if(zoomResetAnimator!=null)zoomResetAnimator.cancel();
            cameraSwitchAnimating=true;
            switchCamera.setEnabled(false);
            switchCamera.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            previewHolder.animate().cancel();
            previewHolder.setCameraDistance(dp(264)*8f);
            previewHolder.animate().rotationY(90f).setDuration(140L).withEndAction(()->{
                frontCamera=!frontCamera;
                try{
                    Preview preview=new Preview.Builder().build();
                    preview.setSurfaceProvider(previewView.getSurfaceProvider());
                    Recorder recorder=new Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(Quality.SD)).build();
                    VideoCapture<Recorder> capture=VideoCapture.withOutput(recorder);
                    cameraProvider.unbindAll();
                    camera=cameraProvider.bindToLifecycle(this,
                            frontCamera?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,capture);
                    videoCapture=capture;
                    torchButton.setVisibility(View.GONE);
                    torchButton.setText("⚡");
                    updateTorchAvailability();
                    previewHolder.setRotationY(-90f);
                    previewHolder.animate().rotationY(0f).setDuration(220L).withEndAction(()->{
                        cameraSwitchAnimating=false;
                        switchCamera.setEnabled(cameraReady&&recording==null);
                    }).start();
                    switchCamera.animate().rotationBy(180f).setDuration(360L).withLayer().start();
                }catch(Exception error){
                    cameraSwitchAnimating=false;
                    fail("Не удалось переключить камеру: "+message(error));
                }
            }).start();
        }

        private void startRecording(){
            if(!cameraReady||cameraSwitchAnimating||recording!=null||cancelled||completed){
                if(!cameraReady)hint.setText("Подключаем камеру…");
                return;
            }
            try{
                if(output.exists())output.delete();
                FileOutputOptions options=new FileOutputOptions.Builder(output).build();
                androidx.camera.video.PendingRecording pending=videoCapture.getOutput()
                        .prepareRecording(activity,options);
                if(ContextCompat.checkSelfPermission(activity,android.Manifest.permission.RECORD_AUDIO)
                        ==android.content.pm.PackageManager.PERMISSION_GRANTED)pending=pending.withAudioEnabled();
                stopping=false;locked=false;paused=false;previewMode=false;
                pausedTotalMs=0L;pauseStartedAt=0L;
                recording=pending.start(ContextCompat.getMainExecutor(activity),event->{
                    if(event instanceof VideoRecordEvent.Start){
                        recordingStarted=true;
                        Window recordingWindow=dialog.getWindow();
                        if(recordingWindow!=null)recordingWindow.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        startedAt=android.os.SystemClock.elapsedRealtime();
                        lastDisplayedTenths=-1L;
                        holdButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                        progressRing.setProgress(0f);progressRing.setVisibility(View.VISIBLE);
                        switchCamera.setEnabled(false);switchCamera.setAlpha(.45f);
                        holdButton.setText("■");
                        holdButton.setBackground(round(0xFFE53935,dp(40)));
                        if(startImmediately){
                            lockRecordingControls();
                        }else{
                            hint.setText("Идёт запись · ← отмена · ↑ закрепить");
                            holdButton.setVisibility(View.VISIBLE);
                            holdButton.animate().scaleX(1.08f).scaleY(1.08f).setDuration(180L).withEndAction(()->{
                                if(recording!=null)holdButton.animate().scaleX(1f).scaleY(1f)
                                        .setDuration(180L).start();
                            }).start();
                        }
                        progressRing.postOnAnimation(tick);
                    }else if(event instanceof VideoRecordEvent.Finalize){
                        progressRing.removeCallbacks(tick);
                        recording=null;recordingStarted=false;
                        VideoRecordEvent.Finalize result=(VideoRecordEvent.Finalize)event;
                        if(cancelled){deleteOutput();shutdown();return;}
                        if(result.hasError()||!output.isFile()||output.length()==0L){
                            fail("Не удалось записать видеокружок");
                            return;
                        }
                        if(locked)showPreview();
                        else sendPreview();
                    }
                });
                hint.setText("Запуск записи…");
            }catch(Exception error){fail("Не удалось начать запись: "+message(error));}
        }

        private final Runnable previewTick=new Runnable(){
            @Override public void run(){
                if(!previewMode||previewMediaPlayer==null)return;
                try{
                    int duration=previewMediaPlayer.getDuration();
                    if(duration>0)progressRing.setProgress(
                            previewMediaPlayer.getCurrentPosition()/(float)duration);
                    if(videoPreview.isPlaying())progressRing.postOnAnimation(this);
                }catch(IllegalStateException ignored){}
            }
        };

        private final Runnable tick=new Runnable(){
            @Override public void run(){
                if(recording==null||!recordingStarted||stopping)return;
                if(paused)return;
                long elapsed=Math.max(0L,android.os.SystemClock.elapsedRealtime()-startedAt-pausedTotalMs);
                long tenths=Math.min(600L,elapsed/100L);
                if(tenths!=lastDisplayedTenths){
                    timer.setText(String.format(java.util.Locale.ROOT,"%02d:%02d.%d",
                            tenths/600,(tenths/10)%60,tenths%10));
                    lastDisplayedTenths=tenths;
                }
                progressRing.setProgress(Math.min(1f,elapsed/60000f));
                if(elapsed>=60000L)stopRecording(false);
                else progressRing.postOnAnimation(this);
            }
        };

        private void stopRecording(boolean cancel){
            if(cancel){cancelled=true;deleteOutput();}
            if(!cancel&&recording!=null&&recordingStarted){
                long now=android.os.SystemClock.elapsedRealtime();
                long elapsed=now-startedAt-pausedTotalMs-(paused?now-pauseStartedAt:0L);
                if(elapsed<800L){
                    cancel();
                    if(listener!=null)listener.onError("Видеокружок должен быть не короче 0,8 секунды");
                    return;
                }
            }
            if(recording==null)return;
            if(stopping)return;
            stopping=true;progressRing.removeCallbacks(tick);
            if(locked){sendButton.setEnabled(false);sendButton.setAlpha(.65f);sendButton.setText("Готово…");}
            pauseButton.setEnabled(false);
            try{recording.stop();}catch(Exception error){
                boolean notifyFailure=!cancelled;
                recording=null;
                recordingStarted=false;
                cancelled=true;
                deleteOutput();
                dialog.dismiss();
                shutdown();
                if(notifyFailure&&listener!=null)
                    listener.onError("Не удалось завершить запись: "+message(error));
                return;
            }
            hint.setText(cancelled?"Запись отменена":"Обрабатываем кружок…");
            holdButton.setBackground(round(accent,dp(40)));
            holdButton.setText("●");
            holdButton.setAlpha(1f);
            holdButton.setTranslationY(0f);
        }

        private void lockRecordingControls(){
            if(recording==null||cancelled||completed)return;
            locked=true;
            hint.setText("Запись закреплена · можно поставить на паузу или завершить");
            holdButton.setVisibility(View.GONE);
            pauseButton.setVisibility(View.VISIBLE);
            sendButton.setVisibility(View.VISIBLE);
            sendButton.setText("Готово");
            controls.setVisibility(View.VISIBLE);
            controls.setAlpha(0f);controls.setTranslationY(dp(12));
            controls.animate().alpha(1f).translationY(0f).setDuration(180L).withLayer().start();
        }

        private void togglePauseOrPreview(){
            if(previewMode){
                if(videoPreview.isPlaying()){
                    videoPreview.pause();progressRing.removeCallbacks(previewTick);pauseButton.setText("▶");
                    pauseButton.setContentDescription("Продолжить предпросмотр");
                }else{
                    videoPreview.start();progressRing.postOnAnimation(previewTick);pauseButton.setText("Ⅱ");
                    pauseButton.setContentDescription("Приостановить предпросмотр");
                }
                return;
            }
            if(recording==null||stopping)return;
            try{
                if(!paused){
                    recording.pause();
                    pauseButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    paused=true;pauseStartedAt=android.os.SystemClock.elapsedRealtime();
                    progressRing.removeCallbacks(tick);
                    pauseButton.setText("▶");
                    pauseButton.setContentDescription("Продолжить запись");
                    hint.setText("Запись на паузе");
                }else{
                    recording.resume();
                    pauseButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    pausedTotalMs+=android.os.SystemClock.elapsedRealtime()-pauseStartedAt;
                    pauseStartedAt=0L;paused=false;
                    pauseButton.setText("Ⅱ");
                    pauseButton.setContentDescription("Поставить запись на паузу");
                    hint.setText("Запись продолжается");
                    progressRing.postOnAnimation(tick);
                }
            }catch(RuntimeException error){fail("Не удалось изменить состояние записи");}
        }

        private void showPreview(){
            previewMode=true;
            progressRing.setProgress(0f);
            progressRing.setVisibility(View.VISIBLE);
            releaseCamera();
            previewView.setVisibility(View.GONE);
            videoPreview.setVisibility(View.VISIBLE);
            videoPreview.setOnPreparedListener(player->{
                // MediaPlayer preparation is asynchronous: the user may have
                // discarded the recording while the preview was loading.
                if(cancelled||!dialog.isShowing()||!previewMode){
                    try{videoPreview.stopPlayback();}catch(RuntimeException ignored){}
                    return;
                }
                previewMediaPlayer=player;
                player.setLooping(true);
                player.setVolume(previewMuted?0f:1f,previewMuted?0f:1f);
                videoPreview.start();
                progressRing.postOnAnimation(previewTick);
            });
            videoPreview.setOnErrorListener((player,what,extra)->{
                if(!cancelled&&dialog.isShowing()&&previewMode)
                    hint.setText("Предпросмотр недоступен, но кружок можно отправить");
                return true;
            });
            videoPreview.setVideoPath(output.getAbsolutePath());
            videoPreview.setOnClickListener(v->togglePreviewMute());
            switchCamera.setVisibility(View.GONE);
            torchButton.setVisibility(View.VISIBLE);
            torchButton.setText("🔊");
            torchButton.setTextColor(Color.WHITE);
            torchButton.setAlpha(1f);
            torchButton.setContentDescription("Отключить звук предпросмотра");
            holdButton.setVisibility(View.GONE);
            pauseButton.setVisibility(View.VISIBLE);
            pauseButton.setEnabled(true);
            pauseButton.setText("Ⅱ");
            pauseButton.setContentDescription("Приостановить предпросмотр");
            sendButton.setVisibility(View.VISIBLE);
            sendButton.setEnabled(true);sendButton.setAlpha(1f);
            sendButton.setText("Отправить");
            sendButton.setContentDescription("Отправить видеокружок");
            discardButton.setVisibility(View.VISIBLE);
            hint.setText("Предпросмотр видеокружка");
            long previewElapsed=android.os.SystemClock.elapsedRealtime()-startedAt-pausedTotalMs
                    -(paused?android.os.SystemClock.elapsedRealtime()-pauseStartedAt:0L);
            int previewTenths=(int)Math.min(600L,Math.max(0L,previewElapsed/100L));
            timer.setText(String.format(java.util.Locale.ROOT,"%02d:%02d.%d",
                    previewTenths/600,(previewTenths/10)%60,previewTenths%10));
        }

        private void togglePreviewMute(){
            previewMuted=!previewMuted;
            torchButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            if(previewMediaPlayer!=null)try{
                previewMediaPlayer.setVolume(previewMuted?0f:1f,previewMuted?0f:1f);
            }catch(IllegalStateException ignored){}
            torchButton.setText(previewMuted?"🔇":"🔊");
            torchButton.setContentDescription(previewMuted
                    ?"Включить звук предпросмотра":"Отключить звук предпросмотра");
        }

        private void sendPreview(){
            if(completed||cancelled)return;
            completed=true;
            View decor=dialog.getWindow()==null?null:dialog.getWindow().getDecorView();
            if(decor==null){finishPreviewSend();return;}
            decor.animate().alpha(0f).translationY(dp(44)).setDuration(160L)
                    .withEndAction(this::finishPreviewSend).start();
        }

        private void finishPreviewSend(){
            if(sendCallbackDelivered)return;
            sendCallbackDelivered=true;
            dialog.dismiss();
            shutdown();
            if(listener!=null)listener.onRecorded(output);
        }

        private void cancel(){
            if(completed)return;
            cancelled=true;stopRecording(true);
            if(recording==null){deleteOutput();shutdown();}
            dialog.dismiss();
        }

        private void fail(String message){
            if(completed)return;
            cancelled=true;
            boolean finalizationPending=recording!=null;
            stopRecording(true);
            deleteOutput();
            dialog.dismiss();
            if(!finalizationPending)shutdown();
            if(listener!=null)listener.onError(message);
        }

        private void deleteOutput(){if(output.exists())output.delete();}
        private void releaseCamera(){
            try{if(cameraProvider!=null)cameraProvider.unbindAll();}catch(Exception ignored){}
            cameraProvider=null;camera=null;videoCapture=null;cameraReady=false;
        }

        private void shutdown(){
            progressRing.removeCallbacks(tick);
            progressRing.removeCallbacks(previewTick);
            if(zoomResetAnimator!=null){zoomResetAnimator.cancel();zoomResetAnimator=null;}
            if(previewMode)try{videoPreview.stopPlayback();}catch(RuntimeException ignored){}
            previewMediaPlayer=null;
            holdButton.animate().cancel();
            previewHolder.animate().cancel();
            cameraSwitchAnimating=false;
            holdButton.setAlpha(1f);
            holdButton.setTranslationY(0f);
            lifecycle.setCurrentState(Lifecycle.State.DESTROYED);
            if(activityCallbacks!=null){
                try{activity.getApplication().unregisterActivityLifecycleCallbacks(activityCallbacks);}
                catch(RuntimeException ignored){}
                activityCallbacks=null;
            }
            restoreScreenFlash();
            Window recordingWindow=dialog.getWindow();
            if(recordingWindow!=null)recordingWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            releaseCamera();

        }
        private final class ProgressRing extends View {
            private final Paint backgroundPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint progressPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF bounds=new RectF();
            private float progress;
            ProgressRing(Activity context,int color){
                super(context);
                backgroundPaint.setStyle(Paint.Style.STROKE);
                backgroundPaint.setStrokeCap(Paint.Cap.ROUND);
                backgroundPaint.setStrokeWidth(dp(3));
                backgroundPaint.setColor(0x66FFFFFF);
                progressPaint.setStyle(Paint.Style.STROKE);
                progressPaint.setStrokeCap(Paint.Cap.ROUND);
                progressPaint.setStrokeWidth(dp(3));
                progressPaint.setColor(color);
                setClickable(false);
            }
            void setProgress(float value){progress=Math.max(0f,Math.min(1f,value));invalidate();}
            @Override protected void onDraw(Canvas canvas){
                super.onDraw(canvas);
                float inset=dp(3);
                bounds.set(inset,inset,getWidth()-inset,getHeight()-inset);
                canvas.drawArc(bounds,-90f,360f,false,backgroundPaint);
                if(progress>0f)canvas.drawArc(bounds,-90f,360f*progress,false,progressPaint);
            }
        }

        private String message(Exception e){return e.getMessage()==null?"ошибка камеры":e.getMessage();}
        private GradientDrawable round(int color,int radius){
            GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
        }
        private android.graphics.drawable.Drawable ripple(int color){
            return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(color),
                    round(0x33222222,dp(24)),null);
        }
        private int dp(int value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    }
}
