package com.dikster.specialgram;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen native controls for an active or incoming private voice call. */
public final class NativeCallDialog extends Dialog {
    public interface Listener {
        void onAccept();
        void onDecline();
        void onHangUp();
        void onToggleMute();
        void onToggleSpeaker();
    }

    private final int backgroundColor,panelColor,textColor,mutedColor,accentColor;
    private final Listener listener;
    private final TextView avatar,name,status,accept,decline,hangup,mute,speaker;
    private TgCallState current;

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

        avatar=new TextView(activity);
        avatar.setGravity(Gravity.CENTER);
        avatar.setText("☎");
        avatar.setTextSize(40);
        avatar.setTextColor(Color.WHITE);
        GradientDrawable avatarBg=new GradientDrawable();
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setColor(accentColor);
        avatar.setBackground(avatarBg);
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

        View spacer=new View(activity);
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
        current=value;
        name.setText(displayName==null||displayName.trim().isEmpty()?"Звонок":displayName);
        if(value==null)return;
        status.setText(value.error.isEmpty()?value.status:value.error);
        mute.setText(value.muted?"Включить микрофон":"Выключить микрофон");
        speaker.setText(value.speaker?"Выключить динамик":"Включить динамик");
        boolean incoming=!value.outgoing&&value.callId>0&&!value.connected\n                &&"Входящий звонок".equals(value.status)&&value.error.isEmpty();
        boolean active=value.connected;
        mute.setVisibility(active?View.VISIBLE:View.GONE);
        speaker.setVisibility(active?View.VISIBLE:View.GONE);
        accept.setVisibility(incoming&&!value.video?View.VISIBLE:View.GONE);
        decline.setVisibility(incoming?View.VISIBLE:View.GONE);
        hangup.setVisibility(!incoming?View.VISIBLE:View.GONE);
        if(value.video){
            status.setText(value.error.isEmpty()?"Видеозвонки пока недоступны в этой версии":value.error);
            accept.setVisibility(View.GONE);
        }
    }

    @Override public void show(){
        super.show();
        Window window=getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(backgroundColor);
            window.setNavigationBarColor(backgroundColor);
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
