package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Full-screen native controls for an active or incoming private voice/video call. */
public final class NativeCallDialog extends Dialog {
    public interface Listener {
        void onAccept();
        void onDecline();
        void onHangUp();
        void onToggleMute();
        void onToggleSpeaker();
        void onSwitchCamera();
    }

    private final int backgroundColor,panelColor,textColor,mutedColor,accentColor;
    private final Listener listener;
    private final NativeAvatarView avatar;
    private final TextView name,status,accept,decline,hangup,mute,speaker,switchCamera;
    private final FrameLayout videoContainer;
    private final ImageView remoteVideo,localVideo;
    private final View spacer;
    private Bitmap lastVideoFrame,lastLocalVideoFrame;
    private TgCallState current;
    private long durationStartAt;
    private final Handler durationHandler=new Handler(Looper.getMainLooper());
    private final Runnable durationTicker=new Runnable(){
        @Override public void run(){
            TgCallState value=current;
            if(value==null||!isShowing())return;
            if(value.connected&&value.connectedAtElapsedRealtime>0L&&value.error.isEmpty())
                status.setText(formatDuration(value.connectedAtElapsedRealtime));
            durationHandler.postDelayed(this,1000L);
        }
    };

    public NativeCallDialog(Activity activity,int background,int panel,int text,int muted,
                            int accent,Listener listener){
        super(activity);
        backgroundColor=background;panelColor=panel;textColor=text;mutedColor=muted;
        accentColor=accent;this.listener=listener;
        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28),dp(32),dp(28),dp(28));
        root.setBackgroundColor(backgroundColor);

        videoContainer=new FrameLayout(activity);
        videoContainer.setVisibility(View.GONE);
        remoteVideo=new ImageView(activity);
        remoteVideo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        remoteVideo.setContentDescription("Видео собеседника");
        remoteVideo.setBackgroundColor(panelColor);
        videoContainer.addView(remoteVideo,new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        localVideo=new ImageView(activity);
        localVideo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        localVideo.setContentDescription("Ваше видео");
        GradientDrawable localVideoBackground=new GradientDrawable();
        localVideoBackground.setColor(panelColor);
        localVideoBackground.setCornerRadius(dp(12));
        localVideo.setBackground(localVideoBackground);
        localVideo.setClipToOutline(true);
        FrameLayout.LayoutParams localVideoParams=new FrameLayout.LayoutParams(dp(104),dp(156),
                Gravity.TOP|Gravity.END);
        localVideoParams.setMargins(0,dp(14),dp(14),0);
        videoContainer.addView(localVideo,localVideoParams);
        root.addView(videoContainer,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,0,1f));

        avatar=new NativeAvatarView(activity,"","З",0L,112,false,false,false,panelColor);
        avatar.setContentDescription("Фотография собеседника");
        root.addView(avatar,new LinearLayout.LayoutParams(dp(112),dp(112)));

        name=new TextView(activity);
        name.setTextColor(textColor);
        name.setTextSize(24);
        name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameParams=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin=dp(28);
        root.addView(name,nameParams);

        status=new TextView(activity);
        status.setTextColor(mutedColor);
        status.setTextSize(15);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin=dp(10);
        root.addView(status,statusParams);

        spacer=new View(activity);
        root.addView(spacer,new LinearLayout.LayoutParams(1,0,1f));

        LinearLayout controls=new LinearLayout(activity);
        controls.setGravity(Gravity.CENTER);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        mute=control(activity,"Микрофон",panelColor,textColor,()->{
            if(listener!=null)listener.onToggleMute();
        });
        speaker=control(activity,"Динамик",panelColor,textColor,()->{
            if(listener!=null)listener.onToggleSpeaker();
        });
        switchCamera=control(activity,"Камера",panelColor,textColor,()->{
            if(listener!=null)listener.onSwitchCamera();
        });
        accept=control(activity,"Ответить",0xff2eaa63,Color.WHITE,()->{
            if(listener!=null)listener.onAccept();
        });
        decline=control(activity,"Отклонить",0xffd84a4a,Color.WHITE,()->{
            if(listener!=null)listener.onDecline();
        });
        hangup=control(activity,"Завершить",0xffd84a4a,Color.WHITE,()->{
            if(listener!=null)listener.onHangUp();
        });
        controls.addView(mute,buttonParams());
        controls.addView(speaker,buttonParams());
        controls.addView(switchCamera,buttonParams());
        root.addView(controls,new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout actions=new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(accept,buttonParams());
        actions.addView(decline,buttonParams());
        actions.addView(hangup,buttonParams());
        LinearLayout.LayoutParams actionsParams=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin=dp(14);
        root.addView(actions,actionsParams);

        setContentView(root);
        setCancelable(false);
        setCanceledOnTouchOutside(false);
    }

    public void update(TgCallState value,String displayName){
        update(value,displayName,"");
    }

    public void update(TgCallState value,String displayName,String avatarPath){
        current=value;
        String safeName=displayName==null||displayName.trim().isEmpty()?"Звонок":displayName;
        name.setText(safeName);
        String initial=safeName.substring(0,1).toUpperCase(java.util.Locale.ROOT);
        avatar.update(avatarPath,initial,value==null?0L:value.userId,112,
                false,false,false,panelColor);
        if(value==null)return;
        long nextDurationStart=value.connected?value.connectedAtElapsedRealtime:0L;
        if(nextDurationStart!=durationStartAt){
            durationHandler.removeCallbacks(durationTicker);
            durationStartAt=nextDurationStart;
            if(durationStartAt>0L)durationHandler.postDelayed(durationTicker,1000L);
        }
        boolean incoming=!value.outgoing&&value.callId>0&&!value.connected
                &&"Входящий звонок".equals(value.status)&&value.error.isEmpty();
        String statusText=!value.error.isEmpty()?value.error:
                value.video&&incoming?"Входящий видеозвонок":value.status;
        if(value.connected&&value.connectedAtElapsedRealtime>0L&&value.error.isEmpty())
            statusText=formatDuration(value.connectedAtElapsedRealtime);
        status.setText(statusText);
        mute.setText(value.muted?"Включить микрофон":"Выключить микрофон");
        speaker.setText(value.speaker?"Выключить динамик":"Включить динамик");
        boolean active=value.connected;
        mute.setVisibility(active?View.VISIBLE:View.GONE);
        speaker.setVisibility(active?View.VISIBLE:View.GONE);
        switchCamera.setVisibility(active&&value.video?View.VISIBLE:View.GONE);
        accept.setVisibility(incoming?View.VISIBLE:View.GONE);
        decline.setVisibility(incoming?View.VISIBLE:View.GONE);
        hangup.setVisibility(!incoming?View.VISIBLE:View.GONE);
        boolean hasRemote=value.video&&value.remoteVideoFrame!=null;
        boolean hasLocal=value.video&&value.localVideoFrame!=null;
        boolean showVideo=hasRemote||hasLocal;
        remoteVideo.setContentDescription(hasRemote?"Видео собеседника":"Ваше видео");
        videoContainer.setVisibility(showVideo?View.VISIBLE:View.GONE);
        remoteVideo.setVisibility(showVideo?View.VISIBLE:View.GONE);
        localVideo.setVisibility(hasRemote&&hasLocal?View.VISIBLE:View.GONE);
        avatar.setVisibility(showVideo?View.GONE:View.VISIBLE);
        spacer.setVisibility(showVideo?View.GONE:View.VISIBLE);
        Bitmap mainFrame=hasRemote?value.remoteVideoFrame:hasLocal?value.localVideoFrame:null;
        int mainRotation=hasRemote?value.remoteVideoRotation:value.localVideoRotation;
        if(mainFrame!=null&&(mainFrame!=lastVideoFrame||(!hasRemote&&mainFrame!=lastLocalVideoFrame))){
            remoteVideo.setImageBitmap(mainFrame);
            remoteVideo.setRotation(mainRotation);
            lastVideoFrame=hasRemote?mainFrame:null;
        }else if(!showVideo&&lastVideoFrame!=null){
            remoteVideo.setImageDrawable(null);
            lastVideoFrame=null;
        }
        if(hasRemote&&hasLocal&&value.localVideoFrame!=lastLocalVideoFrame){
            localVideo.setImageBitmap(value.localVideoFrame);
            localVideo.setRotation(value.localVideoRotation);
            lastLocalVideoFrame=value.localVideoFrame;
        }else if(!hasLocal&&lastLocalVideoFrame!=null){
            localVideo.setImageDrawable(null);
            lastLocalVideoFrame=null;
        }
    }

    private String formatDuration(long startedAt){
        long totalSeconds=Math.max(0L,(SystemClock.elapsedRealtime()-startedAt)/1000L);
        long hours=totalSeconds/3600L;
        long minutes=(totalSeconds/60L)%60L;
        long seconds=totalSeconds%60L;
        return hours>0L?String.format(Locale.ROOT,"%d:%02d:%02d",hours,minutes,seconds)
                :String.format(Locale.ROOT,"%02d:%02d",totalSeconds/60L,seconds);
    }

    @Override public void dismiss(){
        durationHandler.removeCallbacks(durationTicker);
        durationStartAt=0L;
        current=null;
        remoteVideo.setImageDrawable(null);
        localVideo.setImageDrawable(null);
        lastVideoFrame=null;
        lastLocalVideoFrame=null;
        super.dismiss();
    }

    @Override public void show(){
        super.show();
        if(durationStartAt>0L){
            durationHandler.removeCallbacks(durationTicker);
            durationHandler.post(durationTicker);
        }
        Window window=getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(backgroundColor);
            window.setNavigationBarColor(backgroundColor);
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private TextView control(Activity activity,String label,int fill,int foreground,Runnable action){
        TextView view=new TextView(activity);
        view.setText(label);view.setTextColor(foreground);view.setTextSize(13);
        view.setGravity(Gravity.CENTER);view.setPadding(dp(12),dp(14),dp(12),dp(14));
        GradientDrawable bg=new GradientDrawable();bg.setColor(fill);bg.setCornerRadius(dp(22));
        view.setBackground(bg);view.setClickable(true);view.setFocusable(true);
        view.setOnClickListener(v->action.run());
        return view;
    }
    private LinearLayout.LayoutParams buttonParams(){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(52),1f);
        params.leftMargin=dp(4);params.rightMargin=dp(4);
        return params;
    }
    private int dp(float value){
        return Math.round(value*getContext().getResources().getDisplayMetrics().density);
    }
}
