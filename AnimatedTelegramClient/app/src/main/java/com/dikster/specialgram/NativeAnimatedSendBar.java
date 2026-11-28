package com.dikster.specialgram;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Compact per-chat gradual-send control shown directly below the conversation header. */
public final class NativeAnimatedSendBar extends LinearLayout {
    public interface Listener { void onToggle(boolean enabled); }

    private final TextView icon,label;
    private final Switch toggle;
    private Listener listener;
    private boolean changing;

    public NativeAnimatedSendBar(Context context,boolean enabled,int text,int muted,int accent,
                                 int panel,Listener callback){
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(14),dp(2),dp(12),dp(2));
        setMinimumHeight(dp(48));
        icon=new TextView(context);
        icon.setText("➤");icon.setTextSize(20);icon.setGravity(Gravity.CENTER);
        addView(icon,new LayoutParams(dp(34),dp(42)));
        label=new TextView(context);
        label.setText("Постепенная отправка");
        label.setTextSize(14);label.setSingleLine(true);label.setIncludeFontPadding(false);
        LayoutParams labelParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        labelParams.leftMargin=dp(8);addView(label,labelParams);
        toggle=new Switch(context);
        toggle.setShowText(false);
        toggle.setContentDescription("Постепенная отправка");
        addView(toggle,new LayoutParams(LayoutParams.WRAP_CONTENT,dp(44)));
        toggle.setOnCheckedChangeListener((button,checked)->{
            if(!changing&&listener!=null)listener.onToggle(checked);
        });
        update(enabled,text,muted,accent,panel,callback);
    }

    public void update(boolean enabled,int text,int muted,int accent,int panel,Listener callback){
        listener=callback;
        setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,panel,0f));
        icon.setTextColor(accent);label.setTextColor(text);
        int[][] states={new int[]{android.R.attr.state_checked},new int[]{}};
        toggle.setThumbTintList(new ColorStateList(states,new int[]{accent,muted}));
        toggle.setTrackTintList(new ColorStateList(states,
                new int[]{withAlpha(accent,.42f),withAlpha(muted,.30f)}));
        changing=true;
        toggle.setChecked(enabled);
        changing=false;
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private static int withAlpha(int color,float alpha){
        return (color&0x00FFFFFF)|(Math.round(Color.alpha(color)*alpha)<<24);
    }
}
