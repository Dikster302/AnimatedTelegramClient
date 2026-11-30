package com.dikster.specialgram;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

/** Hold-to-record Telegram-compatible voice notes with cancel, lock, preview and explicit send. */
public final class NativeVoiceNoteRecorderDialog {
    public interface Listener {
        void onRecorded(File file,int durationSeconds,byte[] waveform);
        void onRecordedAudioFile(File file,int durationSeconds);
        void onError(String message);
    }
    private NativeVoiceNoteRecorderDialog() {}

    public static void show(Activity activity,int accent,Listener listener) {
        show(activity,accent,listener,false);
    }

    /** Opens the recorder and begins immediately after the user long-presses the chat composer. */
    public static void show(Activity activity,int accent,Listener listener,boolean startImmediately) {
        if(activity==null||activity.isFinishing())return;
        new Session(activity,accent,listener,startImmediately).show();
    }

    private static final class Session {
        final Activity activity; final int accent; final Listener listener;
        final Handler handler=new Handler(Looper.getMainLooper());
        final ArrayList<Byte> samples=new ArrayList<>();
        Dialog dialog; TextView action,hint,timer,previewButton,sendButton,cancelButton;
        MediaRecorder recorder; MediaPlayer player; File output;
        Application.ActivityLifecycleCallbacks lifecycleCallbacks;
        long startedAt; boolean recording,locked,lockedTap,previewing,finished,muted,legacyAudioFile,cancelArmed,preparingPreview;
        int durationSeconds;
        final boolean startImmediately;
        final Runnable ticker=new Runnable(){@Override public void run(){
            if(!recording||recorder==null)return;
            long elapsed=SystemClock.elapsedRealtime()-startedAt;
            timer.setText(String.format(java.util.Locale.ROOT,"%02d:%02d",elapsed/60000,(elapsed/1000)%60));
            try{int amp=recorder.getMaxAmplitude();samples.add((byte)Math.min(127,Math.max(0,(int)(Math.log10(1+amp)/4.8*127))));}
            catch(RuntimeException ignored){samples.add((byte)0);}
            if(elapsed>=300000L){stopRecording();return;}
            handler.postDelayed(this,100L);
        }};

        Session(Activity activity,int accent,Listener listener,boolean startImmediately){
            this.activity=activity;this.accent=accent;this.listener=listener;this.startImmediately=startImmediately;
        }

        void show(){
            dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(22),dp(18),dp(22),dp(18));
            root.setBackground(round(0xF2222C38,dp(22)));
            TextView title=text("Голосовое сообщение",Color.WHITE,18,true);
            root.addView(title,new LinearLayout.LayoutParams(-1,dp(36)));
            hint=text("Удерживайте кнопку и говорите",0xFFB7C2CE,13,false);
            root.addView(hint,new LinearLayout.LayoutParams(-1,dp(28)));
            timer=text("00:00",Color.WHITE,30,true);timer.setGravity(Gravity.CENTER);
            root.addView(timer,new LinearLayout.LayoutParams(-1,dp(70)));
            action=text("●",Color.WHITE,30,true);action.setGravity(Gravity.CENTER);
            action.setBackground(round(accent,dp(42)));action.setContentDescription("Удерживайте для записи голосового сообщения");
            LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(dp(82),dp(82));ap.gravity=Gravity.CENTER;
            ap.topMargin=dp(8);ap.bottomMargin=dp(14);root.addView(action,ap);
            LinearLayout controls=new LinearLayout(activity);controls.setGravity(Gravity.CENTER);
            previewButton=control("Прослушать");sendButton=control("Отправить");cancelButton=control("Отмена");
            controls.addView(previewButton,weight());controls.addView(sendButton,weight());controls.addView(cancelButton,weight());
            root.addView(controls,new LinearLayout.LayoutParams(-1,dp(50)));
            previewButton.setEnabled(false);previewButton.setAlpha(.45f);
            sendButton.setEnabled(false);sendButton.setAlpha(.45f);
            previewButton.setOnClickListener(v->togglePreview());
            sendButton.setOnClickListener(v->send());
            cancelButton.setOnClickListener(v->{cancel();dialog.dismiss();});
            action.setOnTouchListener((v,e)->{
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        downX=e.getRawX();downY=e.getRawY();lockedTap=locked;cancelArmed=false;
                        if(!recording&&!finished){startRecording();return true;}return true;
                    case MotionEvent.ACTION_MOVE:
                        if(recording&&!locked){
                            float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                            if(dx < -dp(90)&&-dx>Math.abs(dy)*1.15f){
                                if(!cancelArmed)action.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                                cancelArmed=true;hint.setText("Отпустите, чтобы отменить");action.setText("×");
                            }else if(dy < -dp(90)&&-dy>Math.abs(dx)*1.15f){
                                if(!locked)action.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                                locked=true;cancelArmed=false;hint.setText("Запись закреплена");action.setText("■");
                            }else if(cancelArmed){
                                cancelArmed=false;hint.setText("Идёт запись · ← отмена · ↑ закрепить");action.setText("■");
                            }
                        }return true;
                    case MotionEvent.ACTION_UP:
                        boolean cancelGesture=cancelArmed;
                        cancelArmed=false;
                        if(recording&&locked){if(lockedTap)stopRecording();lockedTap=false;return true;}
                        if(recording){
                            float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                            if(cancelGesture||(dx < -dp(90)&&-dx>Math.abs(dy)*1.15f))cancelRecording();
                            else stopRecording();
                        }return true;
                    case MotionEvent.ACTION_CANCEL:
                        cancelArmed=false;if(recording&&!locked)cancelRecording();return true;
                }return true;
            });
            action.setOnClickListener(v->{if(recording&&locked)stopRecording();});
            dialog.setContentView(root);dialog.setCancelable(true);
            dialog.setOnCancelListener(d->cancel());
            dialog.setOnDismissListener(d->{
                if(!finished)cancel();
                if(lifecycleCallbacks!=null){
                    try{activity.getApplication().unregisterActivityLifecycleCallbacks(lifecycleCallbacks);}
                    catch(RuntimeException ignored){}
                    lifecycleCallbacks=null;
                }
            });
            lifecycleCallbacks=new Application.ActivityLifecycleCallbacks(){
                @Override public void onActivityPaused(Activity value){
                    if(value==activity){cancel();if(dialog.isShowing())dialog.dismiss();}
                }
                @Override public void onActivityDestroyed(Activity value){
                    if(value==activity){cancel();if(dialog.isShowing())dialog.dismiss();}
                }
                @Override public void onActivityCreated(Activity a,android.os.Bundle b){}
                @Override public void onActivityStarted(Activity a){}
                @Override public void onActivityResumed(Activity a){}
                @Override public void onActivityStopped(Activity a){}
                @Override public void onActivitySaveInstanceState(Activity a,android.os.Bundle b){}
            };
            activity.getApplication().registerActivityLifecycleCallbacks(lifecycleCallbacks);
            Window w=dialog.getWindow();if(w!=null)w.setBackgroundDrawableResource(android.R.color.transparent);
            dialog.show();
            if(w!=null){w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams p=w.getAttributes();
                p.dimAmount=.36f;p.width=WindowManager.LayoutParams.MATCH_PARENT;p.height=WindowManager.LayoutParams.WRAP_CONTENT;
                p.gravity=Gravity.BOTTOM;w.setAttributes(p);w.setLayout(p.width,p.height);}
            com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(root);
            if(startImmediately){
                startRecording();
                if(recording){
                    locked=true;action.setText("■");
                    hint.setText("Запись закреплена · нажмите ■ для завершения");
                }
            }
        }
        float downX,downY;
        void startRecording(){
            try{
                // Android 10+ can record real OGG/Opus voice notes. Older supported
                // devices record AAC/M4A and send it explicitly as an audio file instead.
                legacyAudioFile=Build.VERSION.SDK_INT<29;
                File dir=new File(activity.getCacheDir(),"voice-notes");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Не удалось создать каталог записи");
                output=new File(dir,"voice-"+System.currentTimeMillis()+(legacyAudioFile?".m4a":".ogg"));
                recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(activity):new MediaRecorder();
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                recorder.setAudioChannels(1);
                if(legacyAudioFile){
                    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                    recorder.setAudioSamplingRate(44100);
                    recorder.setAudioEncodingBitRate(64000);
                }else{
                    recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG);
                    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS);
                    recorder.setAudioSamplingRate(48000);
                    recorder.setAudioEncodingBitRate(32000);
                }
                recorder.setOutputFile(output.getAbsolutePath());recorder.prepare();recorder.start();
                startedAt=SystemClock.elapsedRealtime();recording=true;locked=false;cancelArmed=false;samples.clear();
                action.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                action.setText("■");action.setBackground(round(0xFFE53935,dp(42)));
                hint.setText("Идёт запись · ← отмена · ↑ закрепить");
                previewButton.setEnabled(false);sendButton.setEnabled(false);
                previewButton.setAlpha(.45f);sendButton.setAlpha(.45f);
                handler.post(ticker);
            }catch(Exception error){releaseRecorder();if(output!=null)output.delete();output=null;fail("Не удалось начать запись: "+message(error));}
        }
        void stopRecording(){
            if(!recording)return;recording=false;handler.removeCallbacks(ticker);
            durationSeconds=(int)Math.max(1,(SystemClock.elapsedRealtime()-startedAt+999)/1000);
            try{recorder.stop();}catch(RuntimeException error){cancelRecording();fail("Запись не сохранилась. Попробуйте ещё раз.");return;}
            releaseRecorder();
            if(output==null||!output.isFile()||output.length()<256){cancelRecording();fail("Запись получилась пустой.");return;}
            action.setText("▶");action.setBackground(round(accent,dp(42)));
            action.setOnTouchListener(null);hint.setText("Прослушайте запись или отправьте её");
            previewButton.setEnabled(true);sendButton.setEnabled(true);previewButton.setAlpha(1f);sendButton.setAlpha(1f);
            timer.setText(String.format(java.util.Locale.ROOT,"%02d:%02d",durationSeconds/60,durationSeconds%60));
        }
        void togglePreview(){
            if(output==null||!output.isFile())return;
            try{
                if(player!=null){
                    if(preparingPreview)return;
                    if(player.isPlaying()){player.pause();previewButton.setText("Продолжить");}
                    else{player.start();previewButton.setText("Пауза");}
                    return;
                }
                MediaPlayer media=new MediaPlayer();
                player=media;
                media.setDataSource(output.getAbsolutePath());
                media.setOnPreparedListener(prepared->{
                    if(player!=prepared||finished)return;
                    preparingPreview=false;
                    try{prepared.start();previewButton.setText("Пауза");}
                    catch(RuntimeException error){releasePlayer();fail("Не удалось прослушать запись: "+message(error));}
                });
                media.setOnCompletionListener(completed->{
                    if(player!=completed)return;
                    releasePlayer();previewButton.setText("Прослушать");
                });
                media.setOnErrorListener((failedPlayer,what,extra)->{
                    if(player==failedPlayer){
                        releasePlayer();
                        previewButton.setText("Прослушать");
                        fail("Не удалось прослушать запись");
                    }
                    return true;
                });
                preparingPreview=true;
                previewButton.setText("Подготовка…");
                media.prepareAsync();
            }catch(Exception error){releasePlayer();previewButton.setText("Прослушать");
                fail("Не удалось прослушать запись: "+message(error));}
        }
        void send(){
            if(finished||output==null||!output.isFile())return;
            finished=true;releasePlayer();byte[] wave=packWaveform(samples);
            File file=output;int duration=durationSeconds;dialog.dismiss();
            if(listener!=null){
                if(legacyAudioFile)listener.onRecordedAudioFile(file,duration);
                else listener.onRecorded(file,duration,wave);
            }
        }
        void cancelRecording(){
            recording=false;handler.removeCallbacks(ticker);
            try{if(recorder!=null)recorder.stop();}catch(RuntimeException ignored){}
            releaseRecorder();if(output!=null)output.delete();output=null;
            samples.clear();locked=false;action.setText("●");action.setBackground(round(accent,dp(42)));
            action.setOnTouchListener((v,e)->{
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        downX=e.getRawX();downY=e.getRawY();lockedTap=locked;cancelArmed=false;
                        if(!recording&&!finished)startRecording();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if(recording&&!locked){
                            float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                            if(dx < -dp(90)&&-dx>Math.abs(dy)*1.15f){
                                if(!cancelArmed)action.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                                cancelArmed=true;hint.setText("Отпустите, чтобы отменить");action.setText("×");
                            }else if(dy < -dp(90)&&-dy>Math.abs(dx)*1.15f){
                                if(!locked)action.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                                locked=true;cancelArmed=false;hint.setText("Запись закреплена");action.setText("■");
                            }else if(cancelArmed){
                                cancelArmed=false;hint.setText("Идёт запись · ← отмена · ↑ закрепить");action.setText("■");
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        boolean cancelGesture=cancelArmed;
                        cancelArmed=false;
                        if(recording&&locked){if(lockedTap)stopRecording();lockedTap=false;return true;}
                        if(recording){
                            float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                            if(cancelGesture||(dx < -dp(90)&&-dx>Math.abs(dy)*1.15f))cancelRecording();
                            else stopRecording();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        cancelArmed=false;
                        if(recording&&!locked)cancelRecording();
                        return true;
                }
                return true;
            });
            hint.setText("Удерживайте кнопку и говорите");timer.setText("00:00");
        }
        byte[] packWaveform(ArrayList<Byte> source){
            if(source==null||source.isEmpty())return new byte[0];
            final int count=100;
            byte[] packed=new byte[63];
            for(int i=0;i<count;i++){
                int sourceIndex=(int)((long)i*source.size()/count);
                int value=Math.max(0,Math.min(31,(source.get(Math.min(sourceIndex,source.size()-1))&0xFF)/4));
                int bit=i*5,slot=bit/8,offset=bit%8;
                packed[slot]|=(byte)(value<<offset);
                if(offset>3&&slot+1<packed.length)packed[slot+1]|=(byte)(value>>(8-offset));
            }
            return packed;
        }
        void cancel(){if(finished)return;finished=true;handler.removeCallbacks(ticker);releaseRecorder();releasePlayer();if(output!=null&&output.exists())output.delete();}
        void fail(String error){if(listener!=null)listener.onError(error);}
        void releaseRecorder(){if(recorder!=null){try{recorder.reset();}catch(RuntimeException ignored){}try{recorder.release();}catch(RuntimeException ignored){}recorder=null;}}
        void releasePlayer(){preparingPreview=false;if(player!=null){try{player.setOnPreparedListener(null);}catch(RuntimeException ignored){}try{player.setOnCompletionListener(null);}catch(RuntimeException ignored){}try{player.setOnErrorListener(null);}catch(RuntimeException ignored){}try{player.stop();}catch(RuntimeException ignored){}try{player.release();}catch(RuntimeException ignored){}player=null;}}
        TextView control(String value){TextView v=text(value,Color.WHITE,13,true);v.setGravity(Gravity.CENTER);v.setBackground(round(0xFF344252,dp(12)));return v;}
        LinearLayout.LayoutParams weight(){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1f);p.setMargins(dp(3),0,dp(3),0);return p;}
        TextView text(String value,int color,int size,boolean bold){TextView v=new TextView(activity);v.setText(value);v.setTextColor(color);v.setTextSize(size);v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;}
        GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
        int dp(int value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
        String message(Exception e){return e.getMessage()==null?"ошибка аудиозаписи":e.getMessage();}
    }
}
