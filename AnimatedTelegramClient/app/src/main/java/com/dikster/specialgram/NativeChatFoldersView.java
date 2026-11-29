package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Native selectable, horizontally scrollable chat-folder tabs. */
public final class NativeChatFoldersView extends HorizontalScrollView {
    public interface Listener { void onSelect(String folder); }

    private final List<String> folderNames = new ArrayList<>();
    private String selected="Все";
    private int textColor,mutedColor,accentColor;
    private Listener listener;
    private final LinearLayout content;

    public NativeChatFoldersView(Context context,String selected,List<TgChatFolder> folders,
            int text,int muted,int accent,Listener listener){
        super(context);
        setHorizontalScrollBarEnabled(false);
        setFillViewport(true);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
        content=new LinearLayout(context);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setPadding(dp(8),dp(2),dp(8),dp(2));
        content.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        addView(content,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        update(selected,folders,text,muted,accent,listener);
    }

    public void update(String value,List<TgChatFolder> folders,int text,int muted,int accent,Listener callback){
        listener=callback;
        List<String> previousFolders = new ArrayList<>(folderNames);
        folderNames.clear();
        folderNames.add("Все чаты");
        folderNames.add("Личные");
        folderNames.add("Группы");
        folderNames.add("Каналы");
        folderNames.add("Архив");
        if(folders!=null)for(TgChatFolder folder:folders){
            if(folder==null||folder.getTitle().trim().isEmpty())continue;
            String title=folder.getTitle().trim();
            if(!folderNames.contains(title))folderNames.add(title);
        }
        String next=value==null||value.trim().isEmpty()||"Все".equals(value.trim())?"Все чаты":value.trim();
        if(selected.equals(next)&&textColor==text&&mutedColor==muted&&accentColor==accent
                &&previousFolders.equals(folderNames)){
            revealSelected();
            return;
        }
        selected=next;
        textColor=text;
        mutedColor=muted;
        accentColor=accent;
        content.removeAllViews();
        for(String folder:folderNames){
            boolean active=folder.equals(selected);
            LinearLayout item=new LinearLayout(getContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(48));
            item.setPadding(dp(14),dp(5),dp(14),0);
            SpecialgramUi.ensureTouchTarget(item,48);
            item.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,0x00000000,8f));
            item.setFocusable(true);
            item.setClickable(true);
            item.setContentDescription(folder+" — папка чатов");
            item.setSelected(active);

            TextView label=new TextView(getContext());
            label.setText("Все чаты".equals(folder)?"Все":folder);
            label.setTextColor(active?accentColor:textColor);
            label.setTextSize(14);
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            label.setGravity(Gravity.CENTER);
            if(active)label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            item.addView(label,new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,0,1f));
            View indicator=new View(getContext());
            GradientDrawable indicatorShape=new GradientDrawable();
            indicatorShape.setColor(active?accentColor:0x00000000);
            indicatorShape.setCornerRadius(dp(2));
            indicator.setBackground(indicatorShape);
            LinearLayout.LayoutParams indicatorParams=new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,dp(3));
            indicatorParams.topMargin=dp(3);
            indicatorParams.leftMargin=dp(2);
            indicatorParams.rightMargin=dp(2);
            item.addView(indicator,indicatorParams);

            item.setOnClickListener(v->{
                com.dikster.specialgram.anim.SpecialgramAnimations.animateTabSelection(item);
                if(listener!=null)listener.onSelect(folder);
            });
            LinearLayout.LayoutParams itemParams=new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,dp(48));
            itemParams.rightMargin=dp(6);
            content.addView(item,itemParams);
        }
        revealSelected();
    }

    private void revealSelected(){
        post(()->{
            for(int i=0;i<content.getChildCount();i++){
                View child=content.getChildAt(i);
                if(i<folderNames.size()&&folderNames.get(i).equals(selected)){
                    int left=child.getLeft();
                    int right=child.getRight();
                    int visibleLeft=getScrollX();
                    int visibleRight=visibleLeft+getWidth();
                    if(left<visibleLeft)smoothScrollTo(Math.max(0,left-dp(8)),0);
                    else if(right>visibleRight)smoothScrollTo(right-getWidth()+dp(8),0);
                    return;
                }
            }
        });
    }

    private GradientDrawable rounded(int color,float radius){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    private int dp(float value){
        return Math.round(value*getResources().getDisplayMetrics().density);
    }
}
