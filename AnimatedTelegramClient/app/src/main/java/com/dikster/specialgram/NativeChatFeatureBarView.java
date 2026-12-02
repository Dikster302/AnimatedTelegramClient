package com.dikster.specialgram;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Persistent Specialgram gradual-send control, placed directly below the chat header. */
public final class NativeChatFeatureBarView extends LinearLayout {
    public interface Listener { void onToggleAnimated(); }

    private final Switch toggle;
    private Listener listener;
    private boolean checked;

    public NativeChatFeatureBarView(Context context,boolean enabled,int text,int muted,
                                    int accent,int panel,Listener callback) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(context,14),0,dp(context,14),0);
        setMinimumHeight(dp(context,42));
        setBackgroundColor(panel);

        TextView glyph=new TextView(context);
        glyph.setText("➤");
        glyph.setTextSize(15);
        glyph.setTextColor(accent);
        glyph.setGravity(Gravity.CENTER);
        addView(glyph,new LayoutParams(dp(context,28),dp(context,40)));

        TextView label=new TextView(context);
        label.setText("Постепенная отправка");
        label.setTextSize(13);
        label.setTextColor(text);
        label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        label.setIncludeFontPadding(false);
        LayoutParams labelParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        labelParams.leftMargin=dp(context,7);
        addView(label,labelParams);

        toggle=new Switch(context);
        toggle.setShowText(false);
        toggle.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{Color.WHITE,0xFFB8BDC2}));
        toggle.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{accent,0xFF555B61}));
        addView(toggle,new LayoutParams(LayoutParams.WRAP_CONTENT,dp(context,40)));
        toggle.setOnCheckedChangeListener((button,isChecked)->{
            if(isChecked!=checked&&listener!=null)listener.onToggleAnimated();
            checked=isChecked;
        });
        setContentDescription("Постепенная отправка сообщений");
        update(enabled,text,muted,accent,panel,callback);
    }

    public void update(boolean enabled,int text,int muted,int accent,int panel,Listener callback) {
        listener=callback;
        checked=enabled;
        setBackgroundColor(panel);
        toggle.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{Color.WHITE,0xFFB8BDC2}));
        toggle.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{accent,0xFF555B61}));
        toggle.setChecked(enabled);
    }

    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
