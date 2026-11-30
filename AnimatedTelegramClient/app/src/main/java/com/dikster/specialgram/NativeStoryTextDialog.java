package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Editor for Telegram-style text stories rendered as a full-screen story image. */
public final class NativeStoryTextDialog {
    public static final class Result {
        public final String text;
        public final int background;
        public final int font;
        public final int privacyMode;
        public final int activePeriod;
        public final long[] selectedUserIds, excludedUserIds;
        Result(String text,int background,int font,int privacyMode,int activePeriod,
               long[] selectedUserIds,long[] excludedUserIds){
            this.text=text;this.background=background;this.font=font;this.privacyMode=privacyMode;this.activePeriod=activePeriod;
            this.selectedUserIds=selectedUserIds==null?new long[0]:selectedUserIds.clone();
            this.excludedUserIds=excludedUserIds==null?new long[0]:excludedUserIds.clone();
        }
    }
    private NativeStoryTextDialog(){}

    public static void show(Context context,int panelColor,int textColor,int mutedColor,
                            int accentColor,java.util.function.Consumer<Result> onPublish){
        show(context,panelColor,textColor,mutedColor,accentColor,false,onPublish);
    }

    public static void show(Context context,int panelColor,int textColor,int mutedColor,
                            int accentColor,boolean premium,java.util.function.Consumer<Result> onPublish){
        show(context,panelColor,textColor,mutedColor,accentColor,premium,
                java.util.Collections.emptyList(),onPublish);
    }

    public static void show(Context context,int panelColor,int textColor,int mutedColor,
                            int accentColor,boolean premium,List<TgContact> contacts,
                            java.util.function.Consumer<Result> onPublish){
        Dialog dialog=new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context,20),dp(context,18),dp(context,20),dp(context,16));
        GradientDrawable bg=new GradientDrawable();bg.setColor(panelColor);
        bg.setCornerRadius(dp(context,22));sheet.setBackground(bg);

        TextView title=label(context,"Текстовая история",textColor,20,true);
        sheet.addView(title,new LinearLayout.LayoutParams(-1,dp(context,32)));
        TextView hint=label(context,"Напишите текст — он появится на полноэкранном фоне",mutedColor,13,false);
        LinearLayout.LayoutParams hintParams=new LinearLayout.LayoutParams(-1,-2);
        hintParams.bottomMargin=dp(context,12);sheet.addView(hint,hintParams);

        EditText input=new EditText(context);
        input.setTextColor(textColor);input.setHintTextColor(mutedColor);
        input.setHint("Ваша история…");input.setTextSize(18);
        input.setGravity(Gravity.TOP|Gravity.START);
        input.setMinLines(4);input.setMaxLines(7);
        input.setPadding(dp(context,12),dp(context,12),dp(context,12),dp(context,12));
        input.setBackground(round(0x1FFFFFFF,0x557F8B99,dp(context,12)));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});
        sheet.addView(input,new LinearLayout.LayoutParams(-1,dp(context,142)));

        TextView backgroundLabel=label(context,"Фон",textColor,14,true);
        LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,-2);
        labelParams.topMargin=dp(context,14);sheet.addView(backgroundLabel,labelParams);
        Spinner backgrounds=spinner(context,textColor,panelColor,
                new String[]{"Фиолетовый градиент","Синий градиент","Розовый градиент","Тёмный градиент"});
        sheet.addView(backgrounds,new LinearLayout.LayoutParams(-1,dp(context,44)));

        TextView fontLabel=label(context,"Шрифт",textColor,14,true);
        LinearLayout.LayoutParams fontParams=new LinearLayout.LayoutParams(-1,-2);
        fontParams.topMargin=dp(context,10);sheet.addView(fontLabel,fontParams);
        Spinner fonts=spinner(context,textColor,panelColor,
                new String[]{"Современный","С засечками","Моноширинный"});
        sheet.addView(fonts,new LinearLayout.LayoutParams(-1,dp(context,44)));

        TextView preview=label(context,"Предпросмотр истории",Color.WHITE,20,true);
        preview.setGravity(Gravity.CENTER);
        preview.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        preview.setPadding(dp(context,16),dp(context,12),dp(context,16),dp(context,12));
        preview.setMinHeight(dp(context,116));
        preview.setMaxLines(4);
        preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(-1,dp(context,124));
        previewParams.topMargin=dp(context,12);
        sheet.addView(preview,previewParams);

        final int[][] previewPalettes={
                {0xFF542B8A,0xFF211044},{0xFF1266A8,0xFF102C57},
                {0xFFB63D78,0xFF52204F},{0xFF30343B,0xFF090B10}
        };
        Runnable updatePreview=()->{
            String value=input.getText()==null?"":input.getText().toString().trim();
            preview.setText(value.isEmpty()?"Предпросмотр истории":value);
            int palette=Math.max(0,Math.min(previewPalettes.length-1,backgrounds.getSelectedItemPosition()));
            GradientDrawable previewBackground=new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    previewPalettes[palette]);
            previewBackground.setCornerRadius(dp(context,14));
            preview.setBackground(previewBackground);
            int font=fonts.getSelectedItemPosition();
            preview.setTypeface(android.graphics.Typeface.create(
                    font==1?"serif":font==2?"monospace":"sans-serif-medium",
                    android.graphics.Typeface.NORMAL));
        };
        input.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){updatePreview.run();}
            @Override public void afterTextChanged(android.text.Editable editable){}
        });
        android.widget.AdapterView.OnItemSelectedListener previewSelectionListener=
                new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                updatePreview.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        };
        backgrounds.setOnItemSelectedListener(previewSelectionListener);
        fonts.setOnItemSelectedListener(previewSelectionListener);
        updatePreview.run();

        TextView privacyLabel=label(context,"Кто увидит историю",textColor,14,true);
        LinearLayout.LayoutParams privacyParams=new LinearLayout.LayoutParams(-1,-2);
        privacyParams.topMargin=dp(context,10);sheet.addView(privacyLabel,privacyParams);
        Spinner privacy=spinner(context,textColor,panelColor,
                new String[]{"Все","Мои контакты","Близкие друзья","Выбранные пользователи","Все, кроме…","Мои контакты, кроме…"});
        privacy.setSelection(1);
        sheet.addView(privacy,new LinearLayout.LayoutParams(-1,dp(context,44)));

        List<TgContact> audienceContacts=contacts==null?java.util.Collections.emptyList():new ArrayList<>(contacts);
        LinkedHashSet<Long> selectedIds=new LinkedHashSet<>(),excludedIds=new LinkedHashSet<>();
        TextView audienceButton=label(context,"Выбрать пользователей",accentColor,14,true);
        audienceButton.setGravity(Gravity.CENTER);
        audienceButton.setBackground(round(0x1FFFFFFF,0x557F8B99,dp(context,10)));
        LinearLayout.LayoutParams audienceParams=new LinearLayout.LayoutParams(-1,dp(context,40));
        audienceParams.topMargin=dp(context,6);sheet.addView(audienceButton,audienceParams);
        Runnable updateAudience=()->{
            int mode=privacy.getSelectedItemPosition();
            audienceButton.setVisibility(mode>=3?View.VISIBLE:View.GONE);
            LinkedHashSet<Long> active=mode==3?selectedIds:excludedIds;
            audienceButton.setText(mode==3?"Выбрать пользователей ("+active.size()+")":"Исключения ("+active.size()+")");
        };
        privacy.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){updateAudience.run();}
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        audienceButton.setOnClickListener(v->{
            if(audienceContacts.isEmpty()){
                android.widget.Toast.makeText(context,"Список контактов пока пуст или не загружен",android.widget.Toast.LENGTH_LONG).show();return;
            }
            int mode=privacy.getSelectedItemPosition();
            LinkedHashSet<Long> target=mode==3?selectedIds:excludedIds;
            LinkedHashSet<Long> pending=new LinkedHashSet<>(target);
            String[] names=new String[audienceContacts.size()];
            boolean[] checked=new boolean[audienceContacts.size()];
            for(int i=0;i<audienceContacts.size();i++){
                TgContact contact=audienceContacts.get(i);
                names[i]=contact.getName().isEmpty()?contact.getPhone():contact.getName();
                if(contact.getUsername()!=null&&!contact.getUsername().isEmpty())names[i]+="  @"+contact.getUsername();
                checked[i]=pending.contains(contact.getId());
            }
            new android.app.AlertDialog.Builder(context)
                    .setTitle(mode==3?"Кто увидит историю":"Кого исключить")
                    .setMultiChoiceItems(names,checked,(d,which,value)->{
                        long id=audienceContacts.get(which).getId();
                        if(value)pending.add(id);else pending.remove(id);
                    }).setNegativeButton("Отмена",null)
                    .setPositiveButton("Готово",(d,which)->{
                        target.clear();target.addAll(pending);updateAudience.run();
                    }).show();
        });
        updateAudience.run();

        Spinner duration = null;
        if(premium){
            TextView durationLabel=label(context,"Срок хранения",textColor,14,true);
            LinearLayout.LayoutParams durationLabelParams=new LinearLayout.LayoutParams(-1,-2);
            durationLabelParams.topMargin=dp(context,10);sheet.addView(durationLabel,durationLabelParams);
            duration=spinner(context,textColor,panelColor,new String[]{"6 часов","12 часов","24 часа","48 часов"});
            duration.setSelection(2);
            sheet.addView(duration,new LinearLayout.LayoutParams(-1,dp(context,44)));
        }
        final Spinner durationSpinner=duration;

        LinearLayout actions=new LinearLayout(context);
        actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(-1,dp(context,50));
        actionParams.topMargin=dp(context,12);sheet.addView(actions,actionParams);
        TextView cancel=label(context,"Отмена",mutedColor,15,true);
        TextView publish=label(context,"Опубликовать",accentColor,15,true);
        cancel.setGravity(Gravity.CENTER);publish.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(context,14),0,dp(context,14),0);
        publish.setPadding(dp(context,14),0,dp(context,14),0);
        actions.addView(cancel,new LinearLayout.LayoutParams(-2,-1));
        actions.addView(publish,new LinearLayout.LayoutParams(-2,-1));
        cancel.setOnClickListener(v->dialog.dismiss());
        publish.setOnClickListener(v->{
            String value=input.getText()==null?"":input.getText().toString().trim();
            if(value.isEmpty()){
                input.setError("Введите текст истории");return;
            }
            int privacyMode=privacy.getSelectedItemPosition();
            if(privacyMode==3&&selectedIds.isEmpty()){
                android.widget.Toast.makeText(context,"Выбери хотя бы одного пользователя",android.widget.Toast.LENGTH_SHORT).show();return;
            }
            if((privacyMode==4||privacyMode==5)&&excludedIds.isEmpty()){
                android.widget.Toast.makeText(context,"Выбери хотя бы одного пользователя для исключения",android.widget.Toast.LENGTH_SHORT).show();return;
            }
            long[] selected=selectedIds.stream().mapToLong(Long::longValue).toArray();
            long[] excluded=excludedIds.stream().mapToLong(Long::longValue).toArray();
            if(onPublish!=null)onPublish.accept(new Result(value,backgrounds.getSelectedItemPosition(),
                    fonts.getSelectedItemPosition(),privacyMode,
                    durationSpinner==null?86400:new int[]{21600,43200,86400,172800}[durationSpinner.getSelectedItemPosition()],
                    selected,excluded));
            dialog.dismiss();
        });

        dialog.setContentView(sheet);dialog.setCanceledOnTouchOutside(false);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.CENTER;params.dimAmount=.45f;
            window.setAttributes(params);
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private static Spinner spinner(Context context,int textColor,int panelColor,String[] values){
        Spinner spinner=new Spinner(context);
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(context,android.R.layout.simple_spinner_item,values){
            private TextView item(String value){
                TextView view=label(context,value,textColor,14,false);
                view.setPadding(dp(context,12),dp(context,9),dp(context,12),dp(context,9));
                return view;
            }
            @Override public View getView(int position,View convertView,ViewGroup parent){return item(getItem(position));}
            @Override public View getDropDownView(int position,View convertView,ViewGroup parent){
                TextView view=item(getItem(position));view.setBackgroundColor(panelColor);return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(round(0x1FFFFFFF,0x557F8B99,dp(context,10)));
        return spinner;
    }
    private static TextView label(Context context,String value,int color,int size,boolean bold){
        TextView view=new TextView(context);view.setText(value);view.setTextColor(color);view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        return view;
    }
    private static GradientDrawable round(int fill,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(radius);
        d.setStroke(dpStatic(radius),stroke);return d;
    }
    private static int dpStatic(int value){return Math.max(1,value/12);}
    private static int dp(Context context,int value){return Math.round(value*context.getResources().getDisplayMetrics().density);}
}
