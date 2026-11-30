package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Telegram-style media source chooser for creating a story. */
public final class NativeStoryComposerDialog {
    private NativeStoryComposerDialog() { }

    public static void show(Context context,int panelColor,int surfaceColor,int textColor,int mutedColor,int accentColor,Runnable onPhoto,Runnable onVideo,Runnable onCameraPhoto,Runnable onCameraVideo,Runnable onText){
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,20),dp(context,12),dp(context,20),dp(context,18));
        GradientDrawable background=new GradientDrawable();
        background.setColor(panelColor);
        background.setCornerRadii(new float[]{dp(context,22),dp(context,22),dp(context,22),dp(context,22),
                dp(context,8),dp(context,8),dp(context,8),dp(context,8)});
        sheet.setBackground(background);

        TextView handle=new TextView(context);
        handle.setBackground(round(context,Color.luminance(textColor)>.5f?0xFF526170:0xFFB7C0CA,dp(context,3)));
        LinearLayout.LayoutParams handleParams=new LinearLayout.LayoutParams(dp(context,38),dp(context,4));
        handleParams.gravity=Gravity.CENTER;
        handleParams.bottomMargin=dp(context,18);
        handle.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet.addView(handle,handleParams);

        TextView title=label(context,"Добавить историю",textColor,20,true);
        title.setIncludeFontPadding(false);
        sheet.addView(title,new LinearLayout.LayoutParams(-1,dp(context,34)));
        TextView subtitle=label(context,"Выберите, что хотите опубликовать",mutedColor,13,false);
        subtitle.setIncludeFontPadding(false);
        LinearLayout.LayoutParams subtitleParams=new LinearLayout.LayoutParams(-1,dp(context,28));
        subtitleParams.bottomMargin=dp(context,12);
        sheet.addView(subtitle,subtitleParams);

        addChoice(context,sheet,surfaceColor,textColor,mutedColor,accentColor,"T","Текстовая история","Создать историю с текстом и фоном",()->{
            dialog.dismiss();if(onText!=null)onText.run();
        });
        addChoice(context,sheet,surfaceColor,textColor,mutedColor,accentColor,"▧","Фото или изображение","Выбрать фотографию",()->{
            dialog.dismiss();if(onPhoto!=null)onPhoto.run();
        });
        addChoice(context,sheet,surfaceColor,textColor,mutedColor,accentColor,"▶","Видео","Выбрать видеофайл",()->{
            dialog.dismiss();if(onVideo!=null)onVideo.run();
        });

        addChoice(context,sheet,surfaceColor,textColor,mutedColor,accentColor,"▧","Фото с камеры","Сделать снимок",()->{
            dialog.dismiss();if(onCameraPhoto!=null)onCameraPhoto.run();
        });
        addChoice(context,sheet,surfaceColor,textColor,mutedColor,accentColor,"●","Видео с камеры","Записать видео до 60 секунд",()->{
            dialog.dismiss();if(onCameraVideo!=null)onCameraVideo.run();
        });

        TextView cancel=label(context,"Отмена",accentColor,15,true);
        cancel.setIncludeFontPadding(false);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,14)));
        cancel.setFocusable(true);cancel.setClickable(true);
        LinearLayout.LayoutParams cancelParams=new LinearLayout.LayoutParams(-1,dp(context,50));
        cancelParams.topMargin=dp(context,8);
        sheet.addView(cancel,cancelParams);
        cancel.setOnClickListener(v->dialog.dismiss());

        dialog.setContentView(sheet);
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
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnCancelListener(ignored->{sheet.animate().cancel();});
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        sheet.setAlpha(0f);sheet.setTranslationY(dp(context,24));
        sheet.animate().alpha(1f).translationY(0f).setDuration(210L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).withLayer().start();
    }

    private static void addChoice(Context context,LinearLayout parent,int surfaceColor,int textColor,
                                  int mutedColor,int accentColor,String icon,String title,
                                  String subtitle,Runnable action){
        LinearLayout row=new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context,12),dp(context,8),dp(context,12),dp(context,8));
        row.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,14)));
        row.setFocusable(true);row.setClickable(true);
        TextView symbol=label(context,icon,accentColor,24,true);
        symbol.setGravity(Gravity.CENTER);
        row.addView(symbol,new LinearLayout.LayoutParams(dp(context,48),dp(context,48)));
        LinearLayout texts=new LinearLayout(context);texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams=new LinearLayout.LayoutParams(0,-2,1f);
        textParams.leftMargin=dp(context,10);
        row.addView(texts,textParams);
        texts.addView(label(context,title,textColor,15,true));
        TextView hint=label(context,subtitle,mutedColor,12,false);
        LinearLayout.LayoutParams hintParams=new LinearLayout.LayoutParams(-1,-2);
        hintParams.topMargin=dp(context,3);
        texts.addView(hint,hintParams);
        TextView arrow=label(context,"›",mutedColor,26,false);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow,new LinearLayout.LayoutParams(dp(context,28),dp(context,48)));
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,dp(context,66));
        rowParams.bottomMargin=dp(context,8);
        parent.addView(row,rowParams);
        row.setContentDescription(title+". "+subtitle);
        row.setMinimumHeight(dp(context,66));
        symbol.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        arrow.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.setOnClickListener(v->action.run());
    }

    private static TextView label(Context context,String value,int color,int size,boolean bold){
        TextView view=new TextView(context);view.setText(value);view.setTextColor(color);view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        return view;
    }
    private static GradientDrawable round(Context context,int color,int radius){
        GradientDrawable drawable=new GradientDrawable();drawable.setColor(color);
        drawable.setCornerRadius(radius);return drawable;
    }
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
