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
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Native Telegram-style group creation sheet with live member selection. */
public final class NativeCreateGroupDialog {
    public interface Listener { void onCreate(String title,long[] userIds); }
    private static final int DANGER=0xFFFF6B6B;
    private NativeCreateGroupDialog(){ }

    public static void show(Context context,List<TgContact> contacts,int panelColor,int panelLightColor,
                            int textColor,int mutedColor,int accentColor,Listener listener){
        final int uiPanel=panelColor,uiRow=panelLightColor,uiText=textColor,uiMuted=mutedColor,uiAccent=accentColor;
        Dialog dialog=new Dialog(context);
        LinearLayout sheet=new LinearLayout(context);sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,18),dp(context,16),dp(context,18),dp(context,18));
        sheet.setBackground(round(uiPanel,dp(context,28)));

        TextView title=label(context,"Новая группа",uiText,19,true);
        sheet.addView(title,new LinearLayout.LayoutParams(-1,dp(context,34)));
        TextView subtitle=label(context,"Название и участники",uiMuted,13,false);
        LinearLayout.LayoutParams subParams=new LinearLayout.LayoutParams(-1,dp(context,28));
        sheet.addView(subtitle,subParams);

        EditText name=new EditText(context);
        name.setSingleLine(true);name.setTextSize(15);name.setTextColor(uiText);
        name.setHintTextColor(uiMuted);name.setHint("Название группы");
        name.setPadding(dp(context,13),dp(context,8),dp(context,13),dp(context,8));
        name.setBackground(round(uiRow,dp(context,28)));
        sheet.addView(name,new LinearLayout.LayoutParams(-1,dp(context,50)));

        TextView count=label(context,"Участники · 0 выбрано",uiMuted,12,true);
        LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-1,dp(context,34));
        countParams.topMargin=dp(context,10);sheet.addView(count,countParams);

        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(false);
        LinearLayout list=new LinearLayout(context);list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        LinearLayout.LayoutParams scrollParams=new LinearLayout.LayoutParams(-1,0,1f);
        sheet.addView(scroll,scrollParams);
        List<CheckBox> checks=new ArrayList<>();
        List<TgContact> selectableContacts=new ArrayList<>();
        if(contacts!=null)for(TgContact contact:contacts){
            if(contact==null)continue;
            LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context,10),dp(context,5),dp(context,8),dp(context,5));
            row.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,uiRow,dp(context,11)));
            NativeAvatarView avatar=new NativeAvatarView(context,contact.getAvatarPath(),
                    first(contact.getName()),contact.getId(),40,contact.isOnline(),false,false,uiRow);
            row.addView(avatar,new LinearLayout.LayoutParams(dp(context,40),dp(context,40)));
            LinearLayout labels=new LinearLayout(context);labels.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams labelsParams=new LinearLayout.LayoutParams(0,-2,1f);
            labelsParams.leftMargin=dp(context,11);row.addView(labels,labelsParams);
            TextView contactName=label(context,contact.getName(),uiText,14,true);
            contactName.setSingleLine(true);
            contactName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(contactName);
            String status=contact.isOnline()?"в сети":
                    (contact.getUsername().isEmpty()?contact.getPhone():"@"+contact.getUsername());
            TextView contactStatus=label(context,status,uiMuted,11,false);
            contactStatus.setSingleLine(true);
            contactStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams statusParams=new LinearLayout.LayoutParams(-1,-2);
            statusParams.topMargin=dp(context,2);labels.addView(contactStatus,statusParams);
            CheckBox check=new CheckBox(context);
            check.setButtonTintList(android.content.res.ColorStateList.valueOf(uiAccent));
            check.setFocusable(false);
            row.addView(check,new LinearLayout.LayoutParams(dp(context,42),dp(context,48)));
            checks.add(check);
            selectableContacts.add(contact);
            row.setOnClickListener(v->check.setChecked(!check.isChecked()));
            check.setOnCheckedChangeListener((button,checked)->{
                int selected=0;for(CheckBox item:checks)if(item.isChecked())selected++;
                count.setText("Участники · "+selected+" выбрано");
                count.setTextColor(uiMuted);
            });
            LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,dp(context,50));
            rowParams.bottomMargin=dp(context,5);list.addView(row,rowParams);
        }
        if(checks.isEmpty()){
            TextView empty=label(context,"Контакты Telegram ещё не загружены",uiMuted,14,false);
            empty.setGravity(Gravity.CENTER);empty.setPadding(dp(context,8),dp(context,24),dp(context,8),dp(context,24));
            list.addView(empty,new LinearLayout.LayoutParams(-1,-2));
        }

        LinearLayout actions=new LinearLayout(context);actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(-1,dp(context,48));
        actionParams.topMargin=dp(context,12);sheet.addView(actions,actionParams);
        TextView cancel=action(context,"Отмена",uiMuted,uiRow);
        TextView create=action(context,"Создать",Color.WHITE,uiAccent);
        LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,-1,1f);
        half.rightMargin=dp(context,5);actions.addView(cancel,half);
        LinearLayout.LayoutParams other=new LinearLayout.LayoutParams(0,-1,1f);
        other.leftMargin=dp(context,5);actions.addView(create,other);
        cancel.setOnClickListener(v->dialog.dismiss());
        create.setOnClickListener(v->{
            String groupName=name.getText().toString().trim();
            if(groupName.isEmpty()){name.setError("Укажи название группы");name.requestFocus();return;}
            List<Long> ids=new ArrayList<>();
            for(int i=0;i<checks.size();i++){
                if(checks.get(i).isChecked()){
                    ids.add(selectableContacts.get(i).getId());
                }
            }
            if(ids.isEmpty()){
                count.setText("Выбери хотя бы одного участника");
                count.setTextColor(DANGER);return;
            }
            if(ids.size()>200){
                count.setText("В базовой группе может быть не более 200 участников");
                count.setTextColor(DANGER);return;
            }
            long[] userIds=new long[ids.size()];
            for(int i=0;i<ids.size();i++)userIds[i]=ids.get(i);
            dialog.dismiss();
            if(listener!=null)listener.onCreate(groupName,userIds);
        });

        dialog.setContentView(sheet);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=Math.min(dp(context,620),(int)(context.getResources().getDisplayMetrics().heightPixels*.82f));
            params.gravity=Gravity.BOTTOM;params.dimAmount=.4f;
            window.setAttributes(params);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                Math.min(dp(context,620),(int)(context.getResources().getDisplayMetrics().heightPixels*.82f)));
        sheet.setAlpha(0f);sheet.setTranslationY(dp(context,24));
        sheet.animate().alpha(1f).translationY(0f).setDuration(210L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).withLayer().start();
    }

    private static String first(String value){
        return value==null||value.trim().isEmpty()?"?":
                value.trim().substring(0,1).toUpperCase(java.util.Locale.getDefault());
    }

    private static TextView action(Context context,String value,int color,int background){
        TextView view=label(context,value,color,14,true);view.setGravity(Gravity.CENTER);
        view.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,background,dp(context,12)));
        view.setFocusable(true);view.setClickable(true);return view;
    }
    private static TextView label(Context context,String value,int color,int size,boolean bold){
        TextView view=new TextView(context);view.setText(value);view.setTextColor(color);view.setTextSize(size);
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
