package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native confirmation sheet for clearing a Telegram conversation. */
public final class NativeClearHistoryDialog {
    public interface Listener { void onConfirm(boolean forEveryone); }
    private static final int PANEL=0xFF17212B,ROW=0xFF202B36,TEXT=0xFFEAF2F8,
            MUTED=0xFF9AAAB8,ACCENT=0xFF2AABEE,DANGER=0xFFE45B5B;
    private NativeClearHistoryDialog() { }

    public static void show(Context context,String chatTitle,int panelColor,int surfaceColor,
                            int textColor,int mutedColor,int accentColor,Listener listener){
        Dialog dialog=new Dialog(context);
        LinearLayout sheet=new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,20),dp(context,18),dp(context,20),dp(context,18));
        sheet.setBackground(round(panelColor,dp(context,22)));

        TextView title=label(context,"Очистить переписку?",textColor,19,true);
        sheet.addView(title,new LinearLayout.LayoutParams(-1,dp(context,34)));
        String target=chatTitle==null||chatTitle.trim().isEmpty()?"этим собеседником":chatTitle.trim();
        TextView description=label(context,"История сообщений с "+target+" будет удалена у вас. Это действие нельзя отменить.",mutedColor,13,false);
        description.setLineSpacing(dp(context,2),1f);
        LinearLayout.LayoutParams descriptionParams=new LinearLayout.LayoutParams(-1,-2);
        descriptionParams.bottomMargin=dp(context,14);
        sheet.addView(description,descriptionParams);

        CheckBox revoke=new CheckBox(context);
        revoke.setText("Удалить также у всех участников чата");
        revoke.setTextColor(textColor);revoke.setTextSize(14);
        revoke.setButtonTintList(android.content.res.ColorStateList.valueOf(accentColor));
        revoke.setMinHeight(dp(context,52));
        revoke.setPadding(dp(context,4),0,dp(context,4),0);
        revoke.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,12)));
        sheet.addView(revoke,new LinearLayout.LayoutParams(-1,dp(context,52)));

        LinearLayout actions=new LinearLayout(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams=new LinearLayout.LayoutParams(-1,dp(context,50));
        actionsParams.topMargin=dp(context,14);
        sheet.addView(actions,actionsParams);
        TextView cancel=action(context,"Отмена",accentColor,surfaceColor);
        TextView clear=action(context,"Очистить",DANGER,surfaceColor);
        LinearLayout.LayoutParams buttonParams=new LinearLayout.LayoutParams(0,-1,1f);
        buttonParams.rightMargin=dp(context,6);
        actions.addView(cancel,buttonParams);
        LinearLayout.LayoutParams clearParams=new LinearLayout.LayoutParams(0,-1,1f);
        clearParams.leftMargin=dp(context,6);
        actions.addView(clear,clearParams);
        cancel.setOnClickListener(v->dialog.dismiss());
        clear.setOnClickListener(v->{
            boolean forEveryone=revoke.isChecked();
            dialog.dismiss();
            if(listener!=null)listener.onConfirm(forEveryone);
        });

        dialog.setContentView(sheet);
        dialog.setCanceledOnTouchOutside(true);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;params.dimAmount=.4f;
            window.setAttributes(params);
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        sheet.setAlpha(0f);sheet.setTranslationY(dp(context,22));
        sheet.animate().alpha(1f).translationY(0f).setDuration(200L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();
    }

    private static TextView action(Context context,String text,int color,int surfaceColor){
        TextView view=label(context,text,color,14,true);view.setGravity(Gravity.CENTER);
        view.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,12)));
        view.setFocusable(true);view.setClickable(true);return view;
    }
    private static TextView label(Context context,String text,int color,int size,boolean bold){
        TextView view=new TextView(context);view.setText(text);view.setTextColor(color);view.setTextSize(size);
        if(bold)view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return view;
    }
    private static GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
