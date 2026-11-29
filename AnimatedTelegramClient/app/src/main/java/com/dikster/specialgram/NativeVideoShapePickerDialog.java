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
import android.widget.TextView;

/** Telegram-style selector for the six persistent Specialgram video-note display shapes. */
public final class NativeVideoShapePickerDialog {
    public interface Listener { void onSelect(String shape); }
    private static final String[] SHAPES={"circle","square","rounded","heart","star","hexagon"};
    private static final String[] LABELS={"Круг","Квадрат","Скруглённый квадрат","Сердце","Звезда","Шестиугольник"};
    private static final String[] PREVIEWS={"●","■","▣","♥","★","⬡"};
    private NativeVideoShapePickerDialog() { }

    public static void show(Context context,String selected,int panelColor,int surfaceColor,
                            int textColor,int mutedColor,int accentColor,Listener listener) {
        int checked=0;
        for(int i=0;i<SHAPES.length;i++)if(SHAPES[i].equals(selected)){checked=i;break;}
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,20),dp(context,16),dp(context,20),dp(context,18));
        sheet.setBackground(round(panelColor,dp(context,22)));

        TextView title=label(context,"Форма видеосообщения",textColor,19,true);
        sheet.addView(title,new LinearLayout.LayoutParams(-1,dp(context,34)));
        TextView subtitle=label(context,"Выберите форму отображения видеокружка",mutedColor,13,false);
        LinearLayout.LayoutParams sub=new LinearLayout.LayoutParams(-1,dp(context,34));
        sheet.addView(subtitle,sub);

        TextView[] marks=new TextView[SHAPES.length];
        for(int i=0;i<SHAPES.length;i++){
            final int index=i;
            LinearLayout row=new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context,12),0,dp(context,12),0);
            row.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,13)));
            row.setFocusable(true);row.setClickable(true);
            TextView preview=label(context,PREVIEWS[i],accentColor,25,true);
            preview.setGravity(Gravity.CENTER);
            row.addView(preview,new LinearLayout.LayoutParams(dp(context,48),dp(context,50)));
            TextView name=label(context,LABELS[i],textColor,15,i==checked);
            LinearLayout.LayoutParams nameParams=new LinearLayout.LayoutParams(0,dp(context,50),1f);
            nameParams.leftMargin=dp(context,10);
            name.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(name,nameParams);
            TextView mark=label(context,i==checked?"✓":"",accentColor,20,true);
            mark.setGravity(Gravity.CENTER);
            marks[i]=mark;
            row.addView(mark,new LinearLayout.LayoutParams(dp(context,34),dp(context,50)));
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(context,50));
            rp.bottomMargin=dp(context,7);
            sheet.addView(row,rp);
            row.setContentDescription(LABELS[i]+(i==checked?", выбрано":""));
            row.setOnClickListener(v->{
                for(int j=0;j<marks.length;j++){
                    marks[j].setText(j==index?"✓":"");
                    View rowView=(View)marks[j].getParent();
                    if(rowView!=null)rowView.setContentDescription(LABELS[j]+(j==index?", выбрано":""));
                }
                if(listener!=null)listener.onSelect(SHAPES[index]);
                dialog.dismiss();
            });
        }

        TextView cancel=label(context,"Отмена",accentColor,15,true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,surfaceColor,dp(context,13)));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(context,48));
        cp.topMargin=dp(context,5);
        sheet.addView(cancel,cp);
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
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        sheet.setAlpha(0f);sheet.setTranslationY(dp(context,22));
        sheet.animate().alpha(1f).translationY(0f).setDuration(200L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();
    }

    private static TextView label(Context context,String text,int color,int size,boolean bold){
        TextView view=new TextView(context);view.setText(text);view.setTextColor(color);view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return view;
    }
    private static GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }
}
