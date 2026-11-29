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
import java.util.List;

/** Native Telegram Stars gift picker with an explicit confirmation before purchase. */
public final class NativeGiftCatalogDialog {
    public interface Listener { void onSelect(TgGiftOption gift); }
    private NativeGiftCatalogDialog() { }

    public static void show(Context context,List<TgGiftOption> gifts,int textColor,int mutedColor,
                            int accentColor,Listener listener){
        boolean dark=Color.luminance(textColor)>.5f;
        int surface=dark?0xF2171C22:0xFFF5F7FA;
        int card=dark?0x33FFFFFF:0xFFE9EEF4;
        int secondary=dark?mutedColor:0xFF687786;
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout page=new LinearLayout(context);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(context,18),dp(context,18),dp(context,18),dp(context,18));
        page.setBackground(round(surface,dp(context,28)));
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(context,"Подарки",textColor,20,true);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(context,48),1));
        TextView close=label(context,"×",textColor,28,false);close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть каталог подарков");
        close.setBackground(SpecialgramUi.ripple(context,dark?0x33FFFFFF:0x18000000,Color.TRANSPARENT,22f));
        close.setMinimumWidth(dp(context,48));
        header.addView(close,new LinearLayout.LayoutParams(dp(context,48),dp(context,48)));
        close.setOnClickListener(v->dialog.dismiss());page.addView(header);

        TextView caption=label(context,"Выберите подарок и подтвердите отправку за Telegram Stars",secondary,12,false);
        LinearLayout.LayoutParams cp=wrap();cp.bottomMargin=dp(context,12);page.addView(caption,cp);
        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(true);
        LinearLayout list=new LinearLayout(context);list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        if(gifts==null||gifts.isEmpty()){
            TextView empty=label(context,"Сейчас нет доступных для отправки подарков",secondary,14,false);
            empty.setGravity(Gravity.CENTER);empty.setPadding(dp(context,18),dp(context,32),dp(context,18),dp(context,32));
            list.addView(empty,wrap());
        }else{
            for(TgGiftOption gift:gifts){
                LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(context,12),dp(context,10),dp(context,12),dp(context,10));
                row.setBackground(round(card,dp(context,28)));
                LinearLayout.LayoutParams rp=wrap();rp.bottomMargin=dp(context,8);list.addView(row,rp);
                TextView emoji=label(context,gift.getEmoji(),textColor,30,false);
                emoji.setGravity(Gravity.CENTER);
                row.addView(emoji,new LinearLayout.LayoutParams(dp(context,54),dp(context,54)));
                LinearLayout details=new LinearLayout(context);details.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams detailsParams=new LinearLayout.LayoutParams(0,-2,1);detailsParams.leftMargin=dp(context,8);
                row.addView(details,detailsParams);
                TextView name=label(context,gift.isPremium()?"Подарок Premium":"Подарок",textColor,14,true);
                details.addView(name,wrap());
                String price="⭐ "+gift.getStarCount()+" Stars";
                if(gift.getUpgradeStarCount()>0)price+=" · улучшение "+gift.getUpgradeStarCount();
                TextView cost=label(context,price,secondary,12,false);
                details.addView(cost,wrap());
                TextView send=label(context,"Выбрать",Color.WHITE,13,true);
                send.setGravity(Gravity.CENTER);send.setPadding(dp(context,12),dp(context,8),dp(context,12),dp(context,8));
                send.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,accentColor,14f));
                send.setContentDescription("Отправить подарок");
                send.setMinHeight(dp(context,48));
                row.addView(send,new LinearLayout.LayoutParams(-2,dp(context,48)));
                row.setFocusable(true);row.setClickable(true);
                row.setBackground(SpecialgramUi.ripple(context,dark?0x33FFFFFF:0x18000000,card,14f));
                row.setContentDescription("Подарок: "+gift.getEmoji());
                row.setOnClickListener(v->confirm(context,dialog,gift,textColor,mutedColor,accentColor,listener));
                send.setOnClickListener(v->confirm(context,dialog,gift,textColor,mutedColor,accentColor,listener));
            }
        }
        dialog.setContentView(page);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(page);
    }

    private static void confirm(Context context,Dialog catalog,TgGiftOption gift,int textColor,int mutedColor,int accentColor,Listener listener){
        boolean dark=Color.luminance(textColor)>.5f;
        int surface=dark?0xF21B222B:0xFFF5F7FA;
        int secondary=dark?mutedColor:0xFF687786;
        Dialog confirmation=new Dialog(context);
        confirmation.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(context);sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,20),dp(context,18),dp(context,20),dp(context,18));
        sheet.setBackground(round(surface,dp(context,28)));
        TextView title=label(context,"Отправить подарок?",textColor,18,true);
        sheet.addView(title,wrap());
        TextView message=label(context,gift.getEmoji()+"  Подарок за "+gift.getStarCount()+" Telegram Stars",secondary,14,false);
        LinearLayout.LayoutParams mp=wrap();mp.topMargin=dp(context,10);sheet.addView(message,mp);
        LinearLayout buttons=new LinearLayout(context);buttons.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bp=wrap();bp.topMargin=dp(context,18);sheet.addView(buttons,bp);
        TextView cancel=label(context,"Отмена",textColor,14,true);
        cancel.setGravity(Gravity.CENTER);cancel.setMinHeight(dp(context,48));
        cancel.setBackground(SpecialgramUi.ripple(context,dark?0x33FFFFFF:0x18000000,(dark?0xFF303943:0xFFE9EEF4),14f));
        TextView send=label(context,"Отправить",Color.WHITE,14,true);
        send.setGravity(Gravity.CENTER);send.setMinHeight(dp(context,48));
        send.setBackground(SpecialgramUi.ripple(context,0x33FFFFFF,accentColor,14f));
        LinearLayout.LayoutParams action=new LinearLayout.LayoutParams(0,dp(context,48),1f);
        action.rightMargin=dp(context,6);buttons.addView(cancel,action);
        LinearLayout.LayoutParams sendParams=new LinearLayout.LayoutParams(0,dp(context,48),1f);
        sendParams.leftMargin=dp(context,6);buttons.addView(send,sendParams);
        cancel.setOnClickListener(v->confirmation.dismiss());
        send.setOnClickListener(v->{
            confirmation.dismiss();catalog.dismiss();
            if(listener!=null)listener.onSelect(gift);
        });
        confirmation.setContentView(sheet);
        Window window=confirmation.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        confirmation.show();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;params.dimAmount=.38f;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }
    private static TextView label(Context context,String value,int color,int size,boolean bold){
        TextView v=new TextView(context);v.setText(value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private static LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private static GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private static int dp(Context context,int value){return Math.round(value*context.getResources().getDisplayMetrics().density);}
}
