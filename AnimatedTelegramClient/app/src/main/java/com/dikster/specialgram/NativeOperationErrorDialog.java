package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Telegram-style native error sheet for TDLib and media-operation failures. */
public final class NativeOperationErrorDialog {
    private NativeOperationErrorDialog() { }

    public static void show(Context context,String message,Runnable onDismiss,int textColor,int mutedColor,int accentColor){
        boolean light=Color.luminance(textColor)>.5f;
        int sheetColor=light?0xF21B222B:0xF2FFFFFF;
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        int horizontal=dp(context,20);
        sheet.setPadding(horizontal,dp(context,20),horizontal,dp(context,16));
        sheet.setBackground(round(sheetColor,dp(context,24)));

        LinearLayout heading=new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon=label(context,"!",0xFFFF7888,22,true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(round(0x33FF7185,dp(context,24)));
        heading.addView(icon,new LinearLayout.LayoutParams(dp(context,42),dp(context,42)));
        TextView title=label(context,"Не удалось выполнить действие",textColor,17,true);
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-2,1f);
        titleParams.leftMargin=dp(context,12);
        heading.addView(title,titleParams);
        sheet.addView(heading);

        ScrollView scroll=new ScrollView(context);
        TextView details=label(context,message==null||message.trim().isEmpty()
                ?"Неизвестная ошибка":message.trim(),mutedColor,14,false);
        details.setLineSpacing(dp(context,3),1f);
        scroll.addView(details);
        LinearLayout.LayoutParams messageParams=new LinearLayout.LayoutParams(-1,dp(context,220));
        messageParams.topMargin=dp(context,14);
        messageParams.bottomMargin=dp(context,16);
        sheet.addView(scroll,messageParams);

        TextView close=label(context,"Понятно",Color.WHITE,14,true);
        close.setGravity(Gravity.CENTER);
        close.setMinHeight(dp(context,48));
        close.setBackground(SpecialgramUi.ripple(context,light?0x33FFFFFF:0x22000000,accentColor,14f));
        sheet.addView(close,new LinearLayout.LayoutParams(-1,dp(context,48)));
        dialog.setContentView(sheet);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d->{if(onDismiss!=null)onDismiss.run();});
        close.setOnClickListener(v->dialog.dismiss());

        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;
            params.dimAmount=.38f;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private static TextView label(Context context,String value,int color,int size,boolean bold){
        TextView view=new TextView(context);
        view.setText(value);view.setTextColor(color);view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return view;
    }
    private static GradientDrawable round(int color,int radius){
        GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(radius);
        return shape;
    }
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
