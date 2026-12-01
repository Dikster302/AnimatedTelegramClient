package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.Color;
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
    private int textColor,mutedColor,accentColor,panelColor;
    private Listener listener;
    private final LinearLayout content;

    public NativeChatFoldersView(Context context,String selected,List<TgChatFolder> folders,
            int text,int muted,int accent,int panel,Listener listener){
        super(context);
        setHorizontalScrollBarEnabled(false);
        setFillViewport(true);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
        setClipToOutline(true);
        setPadding(dp(4),dp(3),dp(4),dp(3));
        content=new LinearLayout(context);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setPadding(dp(2),0,dp(2),0);
        content.setGravity(Gravity.CENTER | Gravity.CENTER_VERTICAL);
        addView(content,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        update(selected,folders,text,muted,accent,panel,listener);
    }

    public void update(String value,List<TgChatFolder> folders,int text,int muted,int accent,int panel,Listener callback){
        listener=callback;
        List<String> previousFolders = new ArrayList<>(folderNames);
        folderNames.clear();
        folderNames.add("Все чаты");
        if(folders!=null)for(TgChatFolder folder:folders){
            if(folder==null||folder.getTitle().trim().isEmpty())continue;
            String title=folder.getTitle().trim();
            if(!folderNames.contains(title))folderNames.add(title);
        }
        String next=value==null||value.trim().isEmpty()||"Все".equals(value.trim())?"Все чаты":value.trim();
        boolean selectionChanged=!selected.equals(next);
        if(selected.equals(next)&&textColor==text&&mutedColor==muted&&accentColor==accent
                &&panelColor==panel&&previousFolders.equals(folderNames)){
            revealSelected();
            return;
        }
        selected=next;
        textColor=text;
        mutedColor=muted;
        accentColor=accent;
        panelColor=panel;
        GradientDrawable glassRow=new GradientDrawable();
        glassRow.setColor((panelColor&0x00FFFFFF)|(Color.luminance(textColor)>.5f?0xD9000000:0xD9FFFFFF));
        glassRow.setCornerRadius(dp(28));
        glassRow.setStroke(dp(1),(textColor&0x00FFFFFF)|0x26000000);
        setBackground(glassRow);
        content.removeAllViews();
        boolean distributeTabs=folderNames.size()<=6;
        android.view.ViewGroup.LayoutParams currentContentParams=content.getLayoutParams();
        currentContentParams.width=distributeTabs?LayoutParams.MATCH_PARENT:dp(96)*folderNames.size();
        content.setLayoutParams(currentContentParams);
        for(String folder:folderNames){
            boolean active=folder.equals(selected);
            LinearLayout item=new LinearLayout(getContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(40));
            item.setPadding(dp(9),0,dp(9),0);
            SpecialgramUi.ensureTouchTarget(item,40);
            int pillColor=active?((accentColor&0x00FFFFFF)|0x3A000000):0x00000000;
            if(active){
                GradientDrawable selectedPill=new GradientDrawable();
                selectedPill.setColor(pillColor);
                selectedPill.setCornerRadius(dp(28));
                selectedPill.setStroke(dp(1),(accentColor&0x00FFFFFF)|0x55000000);
                GradientDrawable mask=new GradientDrawable();
                mask.setColor(0xFFFFFFFF);
                mask.setCornerRadius(dp(22));
                item.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33FFFFFF),selectedPill,mask));
            }else{
                item.setBackground(SpecialgramUi.ripple(getContext(),0x18FFFFFF,0x00000000,22f));
            }
            item.setFocusable(true);
            item.setClickable(true);
            item.setContentDescription((folder.equals("Все чаты")?"Все":folder)+" — папка чатов");
            item.setSelected(active);

            TextView label=new TextView(getContext());
            label.setText(folder.equals("Все чаты")?"Все":folder);
            label.setTextColor(active?accentColor:mutedColor);
            label.setTextSize(14);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setIncludeFontPadding(false);
            label.setGravity(Gravity.CENTER);
            if(active)label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            item.addView(label,new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,LayoutParams.MATCH_PARENT));

            item.setOnClickListener(v->{
                if(listener!=null)listener.onSelect(folder);
            });
            LinearLayout.LayoutParams itemParams=new LinearLayout.LayoutParams(
                    distributeTabs?0:dp(96),dp(40),distributeTabs?1f:0f);
            itemParams.rightMargin=distributeTabs?0:dp(2);
            content.addView(item,itemParams);
            if(active&&selectionChanged){
                item.setAlpha(0f);item.setScaleX(.94f);item.setScaleY(.94f);
                item.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(175L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).withLayer().start();
            }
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

    private int dp(float value){
        return Math.round(value*getResources().getDisplayMetrics().density);
    }
}
