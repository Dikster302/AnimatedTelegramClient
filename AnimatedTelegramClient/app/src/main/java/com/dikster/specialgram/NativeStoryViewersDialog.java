package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Telegram-style list of people who viewed or reacted to an owned story. */
public final class NativeStoryViewersDialog {
    private NativeStoryViewersDialog(){}

    public static void show(Context context,int panelColor,int textColor,int mutedColor,
                            int accentColor,int viewCount,List<String> viewers,String error){
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context,20),dp(context,18),dp(context,20),dp(context,14));
        GradientDrawable background=new GradientDrawable();
        background.setColor(panelColor);background.setCornerRadius(dp(context,22));
        root.setBackground(background);

        TextView title=new TextView(context);
        title.setText("Просмотры истории");
        title.setTextColor(textColor);title.setTextSize(19);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        root.addView(title,new LinearLayout.LayoutParams(-1,dp(context,32)));

        TextView summary=new TextView(context);
        summary.setText("👁  "+viewCount+" просмотров");
        summary.setTextColor(mutedColor);summary.setTextSize(13);
        LinearLayout.LayoutParams summaryParams=new LinearLayout.LayoutParams(-1,-2);
        summaryParams.bottomMargin=dp(context,12);root.addView(summary,summaryParams);

        ScrollView scroll=new ScrollView(context);
        LinearLayout.LayoutParams scrollParams=new LinearLayout.LayoutParams(-1,dp(context,350));
        root.addView(scroll,scrollParams);
        LinearLayout list=new LinearLayout(context);list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list,new ScrollView.LayoutParams(-1,-2));

        if(error!=null&&!error.trim().isEmpty()){
            TextView message=row(context,error,mutedColor);
            list.addView(message);
        }else if(viewers==null||viewers.isEmpty()){
            TextView empty=row(context,"Пока нет доступных просмотров",mutedColor);
            list.addView(empty);
        }else{
            for(String viewer:viewers){
                if(viewer==null||viewer.trim().isEmpty())continue;
                TextView item=row(context,viewer,textColor);
                item.setBackground(round(0x12FFFFFF,0x227F8B99,dp(context,12)));
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
                params.bottomMargin=dp(context,6);
                list.addView(item,params);
            }
        }

        TextView close=new TextView(context);
        close.setText("Закрыть");close.setTextColor(accentColor);close.setTextSize(15);
        close.setGravity(Gravity.CENTER);close.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams closeParams=new LinearLayout.LayoutParams(-1,dp(context,46));
        closeParams.topMargin=dp(context,8);root.addView(close,closeParams);
        close.setOnClickListener(v->dialog.dismiss());

        dialog.setContentView(root);dialog.setCanceledOnTouchOutside(true);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;params.dimAmount=.45f;
            window.setAttributes(params);
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(root);
    }

    private static TextView row(Context context,String value,int color){
        TextView view=new TextView(context);view.setText(value);view.setTextColor(color);
        view.setTextSize(14);view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(dp(context,12),dp(context,12),dp(context,12),dp(context,12));
        return view;
    }
    private static GradientDrawable round(int fill,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(radius);
        d.setStroke(dp(radius),stroke);return d;
    }
    private static int dp(int value){return Math.max(1,value/12);}
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
