package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native empty/search-empty state for a Telegram conversation. */
public final class NativeEmptyMessagesView extends FrameLayout {
    private final NativeEmptyStateGlyphView icon;
    private final TextView title,subtitle;
    private int mutedColor,textColor;
    public NativeEmptyMessagesView(Context context,boolean searching,String query,String chatKind,
                                   int text,int muted){
        super(context);
        LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);content.setPadding(dp(24),dp(12),dp(24),dp(12));
        boolean initialQuery=searching&&query!=null&&!query.trim().isEmpty();
        icon=new NativeEmptyStateGlyphView(context,initialQuery?NativeEmptyStateGlyphView.SEARCH:
                NativeEmptyStateGlyphView.MESSAGE,muted);
        title=new TextView(context);title.setTextSize(15);title.setGravity(Gravity.CENTER);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        title.setIncludeFontPadding(false);
        subtitle=new TextView(context);subtitle.setTextSize(13);subtitle.setGravity(Gravity.CENTER);
        subtitle.setIncludeFontPadding(false);
        subtitle.setLineSpacing(dp(2),1f);
        content.addView(icon,new LinearLayout.LayoutParams(dp(42),dp(42)));content.addView(title);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
        p.topMargin=dp(6);content.addView(subtitle,p);
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT,Gravity.CENTER);addView(content,fp);
        update(searching,query,chatKind,text,muted);
    }
    public void update(boolean searching,String query,String chatKind,int text,int muted){
        mutedColor=muted;textColor=text;
        boolean hasQuery=searching&&query!=null&&!query.trim().isEmpty();
        icon.update(hasQuery?NativeEmptyStateGlyphView.SEARCH:NativeEmptyStateGlyphView.MESSAGE,mutedColor);
        title.setText(hasQuery?"Ничего не найдено":"Пока нет сообщений");title.setTextColor(textColor);
        subtitle.setText(searching?("Секретный чат".equals(chatKind)
                ?"Поиск по загруженным сообщениям":"Поиск по истории Telegram")
                :"Отправьте первое сообщение");
        subtitle.setTextColor(withAlpha(mutedColor,0.82f));
    }
    private static int withAlpha(int color,float alpha){
        return (color&0x00FFFFFF)|(Math.round(Color.alpha(color)*alpha)<<24);
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
