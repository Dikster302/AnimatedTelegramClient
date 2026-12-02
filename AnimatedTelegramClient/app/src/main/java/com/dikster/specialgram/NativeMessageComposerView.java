package com.dikster.specialgram;

import android.content.Context;
import android.app.Dialog;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.widget.TextView;

/** Native message composer with reply preview, attachments and video-note actions. */
public final class NativeMessageComposerView extends LinearLayout {
    public interface Listener {
        void onDraftChanged(String value);
        void onSend(String value);
        void onSendPhoto();
        default void onSendMedia(Uri uri,boolean video){if(video)onSendVideo();else onSendPhoto();}
        default void onCapturePhoto(){ }
        void onSendVideo();
        void onSendMusic();
        void onSendGif();
        void onSendSticker();
        void onSendDocument();
        void onSendContact();
        void onSendLocation();
        void onRecordVoice();
        void onRecordVideo();
        void onChooseVideoShape();
        void onClearReply();
    }

    private final LinearLayout replyBox, replyLabels;
    private final TextView replyTitle, replyText, clearReply;
    private boolean replyVisible,sendActionVisible;
    private final TextView emojiButton, stickerButton, send;
    private final RecordGlyph record;
    private final AttachmentGlyph attachment;
    private final EditText input;
    private Listener listener;
    private boolean changing,videoMode;
    private int textColor, mutedColor, accentColor, panelColor, panelLightColor;
    private static final ExecutorService ATTACHMENT_PREVIEWS=Executors.newSingleThreadExecutor();

    public NativeMessageComposerView(Context context,String draft,TgMessage replyingTo,String chatTitle,
                                     int text,int muted,int accent,int panel,int panelLight,
                                     Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(8),dp(4),dp(8),dp(4));
        replyBox=new LinearLayout(context);replyBox.setOrientation(HORIZONTAL);
        replyBox.setGravity(Gravity.CENTER_VERTICAL);
        replyBox.setPadding(dp(10),dp(6),dp(4),dp(6));
        GradientDrawable replyBg=new GradientDrawable();replyBg.setColor(panelLight);replyBg.setCornerRadius(dp(28));
        replyBox.setBackground(replyBg);
        replyLabels=new LinearLayout(context);replyLabels.setOrientation(VERTICAL);
        replyTitle=text(context,"",accent,12,true);
        replyTitle.setIncludeFontPadding(false);
        replyText=text(context,"",text,12,false);replyText.setSingleLine(true);
        replyText.setIncludeFontPadding(false);
        replyText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        replyLabels.addView(replyTitle);replyLabels.addView(replyText);
        replyBox.addView(replyLabels,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
        clearReply=text(context,"✕",muted,18,false);clearReply.setGravity(Gravity.CENTER);
        SpecialgramUi.ensureTouchTarget(clearReply,48);
        clearReply.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,24f));
        replyBox.addView(clearReply,new LayoutParams(dp(48),dp(44)));
        clearReply.setContentDescription("Убрать ответ");
        clearReply.setOnClickListener(v->{if(this.listener!=null)this.listener.onClearReply();});
        addView(replyBox,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        replyBox.setVisibility(GONE);

        LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams rowParams=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        rowParams.topMargin=dp(1);addView(row,rowParams);
        emojiButton=new EmojiGlyph(context);
        emojiButton.setTextColor(muted);
        SpecialgramUi.ensureTouchTarget(emojiButton,44);
        emojiButton.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,24f));
        emojiButton.setContentDescription("Открыть панель эмодзи");
        row.addView(emojiButton,new LayoutParams(dp(44),dp(48)));
        emojiButton.setOnClickListener(this::showEmojiPicker);

        stickerButton=text(context,"✦",muted,22,true);
        stickerButton.setGravity(Gravity.CENTER);
        SpecialgramUi.ensureTouchTarget(stickerButton,44);
        stickerButton.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,24f));
        stickerButton.setContentDescription("Открыть стикеры");
        row.addView(stickerButton,new LayoutParams(dp(40),dp(48)));
        stickerButton.setOnClickListener(v->{if(this.listener!=null)this.listener.onSendSticker();});

        input=new EditText(context);input.setTextSize(16);input.setTextColor(text);
        input.setHintTextColor(muted);input.setHint("Сообщение");
        input.setIncludeFontPadding(false);
        input.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        input.setPadding(dp(12),dp(8),dp(12),dp(8));
        input.setMinHeight(dp(44));input.setMaxLines(4);
        input.setImeOptions(EditorInfo.IME_ACTION_NONE);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        GradientDrawable inputBg=new GradientDrawable();inputBg.setColor(panelLight);inputBg.setCornerRadius(dp(22));
        input.setBackground(inputBg);
        row.addView(input,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
        attachment=new AttachmentGlyph(context,muted);
        SpecialgramUi.ensureTouchTarget(attachment,44);
        attachment.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,24f));
        LayoutParams attachmentParams=new LayoutParams(dp(44),dp(48));
        attachmentParams.leftMargin=dp(2);
        row.addView(attachment,attachmentParams);
        attachment.setContentDescription("Прикрепить файл, фото или видео");
        attachment.setOnClickListener(this::showAttachments);
        record=new RecordGlyph(context,accent);
        SpecialgramUi.ensureTouchTarget(record,48);
        LayoutParams recordParams=new LayoutParams(dp(48),dp(49));recordParams.leftMargin=dp(5);
        row.addView(record,recordParams);
        record.setBackground(SpecialgramUi.ripple(context,Color.luminance(text)>.5f?0x33FFFFFF:0x22000000,panelLight,24f));
        updateRecordMode();
        record.setFocusable(true);
        record.setOnClickListener(v->{videoMode=!videoMode;updateRecordMode();record.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);});
        record.setOnLongClickListener(v->{if(this.listener!=null){if(videoMode)this.listener.onRecordVideo();else this.listener.onRecordVoice();}return true;});
        send=new SendGlyph(context);
        send.setTextColor(Color.WHITE);
        SpecialgramUi.ensureTouchTarget(send,48);
        LayoutParams sendParams=new LayoutParams(dp(48),dp(49));sendParams.leftMargin=dp(5);
        row.addView(send,sendParams);
        send.setVisibility(GONE);
        send.setBackground(SpecialgramUi.ripple(context, 0x33FFFFFF, panelLight, 24f));
        send.setContentDescription("Отправить сообщение");
        send.setOnClickListener(v->submit());
        input.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                String value=s==null?"":s.toString();
                send.setEnabled(!value.trim().isEmpty());
                send.setAlpha(value.trim().isEmpty()?0.55f:1f);
                boolean hasText=!value.trim().isEmpty();
                setSendActionVisible(hasText);
                send.setBackground(SpecialgramUi.ripple(getContext(),
                        Color.luminance(textColor)>.5f?0x33FFFFFF:0x22000000,
                        hasText?accentColor:panelLightColor,24f));
                send.setTextColor(hasText?Color.WHITE:mutedColor);
                send.setContentDescription(hasText?"Отправить сообщение":"Введите сообщение для отправки");
                if(!changing&&NativeMessageComposerView.this.listener!=null)
                    NativeMessageComposerView.this.listener.onDraftChanged(value);
            }
            @Override public void afterTextChanged(Editable e){}
        });
        update(draft,replyingTo,chatTitle,text,muted,accent,panel,panelLight,listener);
    }

    public void update(String draft,TgMessage replyingTo,String chatTitle,int text,int muted,
                       int accent,int panel,int panelLight,Listener callback) {
        listener=callback;textColor=text;mutedColor=muted;accentColor=accent;
        panelColor=panel;panelLightColor=panelLight;
        draft=draft==null?"":draft;
        chatTitle=chatTitle==null?"":chatTitle;
        setBackgroundColor(panelColor);
        input.setTextColor(textColor);input.setHintTextColor(mutedColor);
        GradientDrawable inputBg=new GradientDrawable();inputBg.setColor(panelLightColor);inputBg.setCornerRadius(dp(22));
        input.setBackground(inputBg);
        record.setColor(accentColor);attachment.setColor(mutedColor);
        emojiButton.setTextColor(mutedColor);
        stickerButton.setTextColor(mutedColor);
        record.setBackground(SpecialgramUi.ripple(getContext(),Color.luminance(textColor)>.5f?0x33FFFFFF:0x22000000,panelLightColor,24f));
        GradientDrawable replyBg=new GradientDrawable();replyBg.setColor(panelLightColor);replyBg.setCornerRadius(dp(10));
        replyBox.setBackground(replyBg);replyTitle.setTextColor(accentColor);
        replyText.setTextColor(textColor);clearReply.setTextColor(mutedColor);
        boolean hasReply=replyingTo!=null;
        setReplyVisible(hasReply);
        if(hasReply){
            replyTitle.setText(replyingTo.getOutgoing()?"Ответ на ваше сообщение":"Ответ на сообщение "+chatTitle);
            replyText.setText(replyingTo.getText());
        }
        if(!draft.equals(input.getText().toString())){
            changing=true;input.setText(draft);input.setSelection(input.length());changing=false;
        }
        boolean enabled=!draft.trim().isEmpty();
        send.setEnabled(enabled);send.setAlpha(enabled?1f:0.55f);
        setSendActionVisible(enabled);
        send.setBackground(SpecialgramUi.ripple(getContext(),
                Color.luminance(textColor)>.5f?0x33FFFFFF:0x22000000,
                enabled ? accentColor : panelLightColor, 24f));
        send.setTextColor(enabled?Color.WHITE:mutedColor);
        send.setContentDescription(enabled ? "Отправить сообщение" : "Введите сообщение для отправки");
    }

    private void submit(){
        String value=input.getText().toString().trim();
        if(value.isEmpty()||listener==null)return;
        changing=true;input.setText("");changing=false;
        listener.onDraftChanged("");
        listener.onSend(value);
    }

    public void openEmojiPicker(){
        showEmojiPicker(emojiButton);
    }

    private void showEmojiPicker(View anchor){
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(getContext());
        sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(16),dp(12),dp(16),dp(14));
        GradientDrawable surface=new GradientDrawable();
        surface.setColor(Color.luminance(textColor)>.5f?0xF51F2023:0xF5F5F6F7);
        surface.setCornerRadii(new float[]{dp(28),dp(28),dp(28),dp(28),0,0,0,0});
        sheet.setBackground(surface);
        View handle=new View(getContext());
        GradientDrawable handleBg=new GradientDrawable();
        handleBg.setColor(Color.luminance(textColor)>.5f?0x66FFFFFF:0x55000000);
        handleBg.setCornerRadius(dp(3));handle.setBackground(handleBg);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(38),dp(5));
        hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(10);sheet.addView(handle,hp);
        TextView heading=text(getContext(),"Эмодзи",textColor,17,true);
        sheet.addView(heading,new LayoutParams(LayoutParams.MATCH_PARENT,dp(34)));
        LinearLayout mediaNavigation=new LinearLayout(getContext());
        mediaNavigation.setOrientation(HORIZONTAL);
        mediaNavigation.setGravity(Gravity.CENTER);
        mediaNavigation.setPadding(0,dp(2),0,dp(6));
        addMediaNavigationTab(mediaNavigation,"Эмодзи",true,null);
        addMediaNavigationTab(mediaNavigation,"Стикеры",false,()->{
            dialog.dismiss();
            if(listener!=null)listener.onSendSticker();
        });
        addMediaNavigationTab(mediaNavigation,"GIF",false,()->{
            dialog.dismiss();
            if(listener!=null)listener.onSendGif();
        });
        sheet.addView(mediaNavigation,new LayoutParams(LayoutParams.MATCH_PARENT,dp(40)));
        EditText search=new EditText(getContext());
        search.setSingleLine(true);search.setTextSize(14);search.setTextColor(textColor);
        search.setHintTextColor(mutedColor);search.setHint("Поиск: смех, сердце, огонь…");
        search.setCompoundDrawablePadding(dp(8));
        search.setPadding(dp(12),0,dp(12),0);
        search.setBackground(roundBackground(panelLightColor,dp(28)));
        sheet.addView(search,new LayoutParams(LayoutParams.MATCH_PARENT,dp(42)));
        String[][] groups={
            {"Частые","😀","😂","🥰","😍","😊","😉","😘","😎","🤔","😭","😡","👍","👎","👏","🙏","🔥","❤️","💜","✨","🎉","🚀","💯","🤝"},
            {"Смайлы","😀","😃","😄","😁","😆","😅","😂","🤣","🥲","☺️","😊","😇","🙂","🙃","😉","😌","😍","🥰","😘","😗","😙","😚","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🫢","🫣","🤫","🤔","🫡","🤐","🤨","😐","😑","😶","😏","😒","🙄","😬","🤥","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🥵","🥶","🥴","😵","🤯","🥳","🥸","😎","🤓","🧐"},
            {"Жесты","👋","🤚","🖐️","✋","🖖","👌","🤌","🤏","✌️","🤞","🫰","🤟","🤘","🤙","👈","👉","👆","👇","☝️","👍","👎","✊","👊","🤛","🤜","👏","🙌","👐","🤲","🤝","🙏","✍️","💅","💪"},
            {"Сердца","❤️","🧡","💛","💚","💙","💜","🖤","🩶","🤍","🤎","🩷","🩵","🩶","💔","❤️‍🔥","❤️‍🩹","💕","💞","💓","💗","💖","💘","💝","💟","♥️","❣️","💌"},
            {"Природа","🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🙈","🙉","🙊","🐔","🐧","🐦","🦆","🦅","🦉","🦋","🐢","🐍","🐬","🐳","🦈","🌸","🌹","🌻","🌈","☀️","🌙","⭐","⚡","🔥","❄️"},
            {"Еда","🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍒","🍑","🥭","🍍","🥥","🥝","🍅","🥑","🥦","🥕","🌽","🌶️","🍕","🍔","🍟","🌭","🍿","🧂","🍩","🍪","🎂","🍰","🍫","☕","🧋"},
            {"Активности","⚽","🏀","🏈","⚾","🎾","🏐","🎱","🏓","🏸","🥊","🥋","⛷️","🏂","🏋️","🚴","🏆","🥇","🎮","🎯","🎲","🎸","🎹","🎤","🎧","🎬","🎨","🎭","🎉","🎊","🎁","🚀","✈️","🚗"}
        };
        LinearLayout tabs=new LinearLayout(getContext());
        tabs.setOrientation(HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        String[] tabNames={"◷","☻","♧","♥","♣","☕","⚽"};
        String[] tabDescriptions={"Недавние","Смайлы и люди","Жесты и части тела","Сердца и символы","Животные и природа","Еда и напитки","Активности и транспорт"};
        final int[] selected={0};
        LinearLayout grid=new LinearLayout(getContext());
        grid.setOrientation(VERTICAL);
        android.widget.HorizontalScrollView tabScroll=new android.widget.HorizontalScrollView(getContext());
        tabScroll.setHorizontalScrollBarEnabled(false);
        for(int i=0;i<tabNames.length;i++){
            final int index=i;
            TextView tab=text(getContext(),tabNames[i],i==0?accentColor:mutedColor,19,true);
            tab.setGravity(Gravity.CENTER);tab.setPadding(dp(10),0,dp(10),0);
            tab.setContentDescription(tabDescriptions[i]);
            tab.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,
                    i==0?(Color.luminance(textColor)>.5f?0x332D9BEF:0x223390EC):Color.TRANSPARENT,28f));
            tabs.addView(tab,new LayoutParams(LayoutParams.WRAP_CONTENT,dp(42)));
            tab.setOnClickListener(v->{selected[0]=index;search.setText("");
                renderEmojiGrid(grid,index==0?recentEmojiList(java.util.Arrays.copyOfRange(groups[0],1,groups[0].length))
                        :java.util.Arrays.copyOfRange(groups[index],1,groups[index].length),dialog);
                for(int j=0;j<tabs.getChildCount();j++){
                    TextView item=(TextView)tabs.getChildAt(j);
                    item.setTextColor(j==index?accentColor:mutedColor);
                    item.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,
                            j==index?(Color.luminance(textColor)>.5f?0x332D9BEF:0x223390EC):Color.TRANSPARENT,28f));
                }});
        }
        tabScroll.addView(tabs);
        sheet.addView(tabScroll,new LayoutParams(LayoutParams.MATCH_PARENT,dp(44)));
        android.widget.ScrollView scroll=new android.widget.ScrollView(getContext());
        scroll.setFillViewport(true);scroll.addView(grid);
        sheet.addView(scroll,new LayoutParams(LayoutParams.MATCH_PARENT,dp(270)));
        renderEmojiGrid(grid,recentEmojiList(java.util.Arrays.copyOfRange(groups[0],1,groups[0].length)),dialog);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int st,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int st,int before,int count){
                String query=s.toString().trim().toLowerCase(java.util.Locale.ROOT);
                if(query.isEmpty()){renderEmojiGrid(grid,selected[0]==0
                        ?recentEmojiList(java.util.Arrays.copyOfRange(groups[0],1,groups[0].length))
                        :java.util.Arrays.copyOfRange(groups[selected[0]],1,groups[selected[0]].length),dialog);return;}
                java.util.LinkedHashSet<String> matches=new java.util.LinkedHashSet<>();
                for(String[] group:groups)for(int i=1;i<group.length;i++){
                    String emoji=group[i];
                    if(emoji.contains(query)||matchesEmojiQuery(emoji,query))matches.add(emoji);
                }
                renderEmojiGrid(grid,matches.toArray(new String[0]),dialog);
            }
            @Override public void afterTextChanged(android.text.Editable e){}
        });
        dialog.setContentView(sheet);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.dimAmount=.28f;params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.BOTTOM;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private void addMediaNavigationTab(LinearLayout parent,String title,boolean selected,Runnable action){
        TextView tab=text(getContext(),title,selected?accentColor:textColor,13,true);
        tab.setGravity(Gravity.CENTER);
        tab.setFocusable(true);
        tab.setClickable(true);
        tab.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,
                selected?(accentColor&0x00FFFFFF)|0x33000000:panelLightColor,14f));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(34),1f);
        params.setMargins(dp(3),0,dp(3),0);
        parent.addView(tab,params);
        if(action!=null)tab.setOnClickListener(v->action.run());
    }

    private void updateRecordMode(){record.setMode(videoMode);record.setContentDescription(videoMode?"Видеокружок включён. Нажмите для переключения на голосовое сообщение; удерживайте для записи":"Голосовое сообщение включено. Нажмите для переключения на видеокружок; удерживайте для записи");}

    private void setSendActionVisible(boolean hasText){
        if(sendActionVisible==hasText){
            View active=hasText?send:record;
            View inactive=hasText?record:send;
            active.animate().cancel();inactive.animate().cancel();
            active.setVisibility(VISIBLE);active.setScaleX(1f);active.setScaleY(1f);
            inactive.setVisibility(GONE);inactive.setScaleX(1f);inactive.setScaleY(1f);
            return;
        }
        sendActionVisible=hasText;
        View appearing=hasText?send:record;
        View disappearing=hasText?record:send;
        appearing.animate().cancel();disappearing.animate().cancel();
        // Normalize the outgoing control before starting a new transition. This also
        // prevents a stale animation end-action from hiding the control after rapid typing.
        disappearing.setScaleX(1f);disappearing.setScaleY(1f);
        appearing.setVisibility(VISIBLE);
        appearing.setScaleX(.78f);appearing.setScaleY(.78f);
        disappearing.animate().scaleX(.78f).scaleY(.78f).setDuration(105L)
                .withLayer().withEndAction(()->{
                    if(sendActionVisible==hasText){
                        disappearing.setVisibility(GONE);
                        disappearing.setScaleX(1f);disappearing.setScaleY(1f);
                    }
                }).start();
        appearing.animate().scaleX(1f).scaleY(1f).setDuration(155L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).withLayer().start();
    }

    private void setReplyVisible(boolean visible){
        if(replyVisible==visible)return;
        replyVisible=visible;
        replyBox.animate().cancel();
        if(visible){
            replyBox.setVisibility(VISIBLE);
            replyBox.setAlpha(0f);
            replyBox.setTranslationY(dp(7));
            replyBox.animate().alpha(1f).translationY(0f).setDuration(165L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).withLayer().start();
        }else{
            replyBox.animate().alpha(0f).translationY(dp(6)).setDuration(125L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).withLayer()
                    .withEndAction(()->{
                        if(!replyVisible){
                            replyBox.setVisibility(GONE);
                            replyBox.setAlpha(1f);
                            replyBox.setTranslationY(0f);
                        }
                    }).start();
        }
    }

    private String[] recentEmojiList(String[] fallback){
        android.content.SharedPreferences prefs=getContext().getSharedPreferences("specialgram_emoji",Context.MODE_PRIVATE);
        String ordered=prefs.getString("recent_ordered","");
        if(ordered!=null&&!ordered.isEmpty()){
            java.util.ArrayList<String> values=new java.util.ArrayList<>();
            for(String value:ordered.split("\n"))if(!value.isEmpty()&&!values.contains(value))values.add(value);
            if(!values.isEmpty())return values.toArray(new String[0]);
        }
        // Migrate older installs that stored recents as a Set (whose order is not guaranteed).
        java.util.Set<String> legacy=prefs.getStringSet("recent",java.util.Collections.emptySet());
        if(legacy==null||legacy.isEmpty())return fallback;
        java.util.ArrayList<String> migrated=new java.util.ArrayList<>(legacy);
        prefs.edit().putString("recent_ordered",android.text.TextUtils.join("\n",migrated)).apply();
        return migrated.toArray(new String[0]);
    }

    private void rememberRecentEmoji(String emoji){
        android.content.SharedPreferences prefs=getContext().getSharedPreferences("specialgram_emoji",Context.MODE_PRIVATE);
        java.util.ArrayList<String> values=new java.util.ArrayList<>();
        String ordered=prefs.getString("recent_ordered","");
        if(ordered!=null&&!ordered.isEmpty())for(String value:ordered.split("\n"))
            if(!value.isEmpty()&&!values.contains(value))values.add(value);
        if(values.isEmpty()){
            java.util.Set<String> legacy=prefs.getStringSet("recent",java.util.Collections.emptySet());
            if(legacy!=null)values.addAll(legacy);
        }
        values.remove(emoji);values.add(0,emoji);
        while(values.size()>32)values.remove(values.size()-1);
        prefs.edit().putString("recent_ordered",android.text.TextUtils.join("\n",values)).apply();
    }

    private boolean matchesEmojiQuery(String emoji,String query){
        String words="";
        if("😀 😃 😄 😁 😆 😅 😂 🤣 🥲 ☺️ 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🫢 🫣 🤫 🤔 🫡 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🥵 🥶 🥴 😵 🤯 🥳 🥸 😎 🤓 🧐".contains(emoji)){
            if("😂 🤣 😅 😆".contains(emoji))words="смех смеяться смешно ржу";
            else if("😍 🥰 😘 😗 😙 😚".contains(emoji))words="любовь влюблен поцелуй сердце";
            else if("😭 😔 😪".contains(emoji))words="грусть плакать слезы";
            else if("😡 🤬".contains(emoji))words="злость злой бесит";
            else if("😎 🤓 🧐".contains(emoji))words="круто очки умный";
            else if("🤔 🧐".contains(emoji))words="думать вопрос задумался";
            else if("🥳 🎉".contains(emoji))words="праздник вечеринка день рождения";
            else if("🤗 😊 🙂".contains(emoji))words="улыбка радость привет";
        }
        if("❤️ 🧡 💛 💚 💙 💜 🖤 🩶 🤍 🤎 🩷 🩵 💔 ❤️‍🔥 ❤️‍🩹 💕 💞 💓 💗 💖 💘 💝 💟 ♥️ ❣️".contains(emoji))
            words+=" сердце любовь";
        if("🔥".equals(emoji))words+=" огонь горячо круто";
        if("👍".equals(emoji))words+=" лайк хорошо да одобрение";
        if("👎".equals(emoji))words+=" дизлайк плохо нет";
        if("🙏".equals(emoji))words+=" спасибо пожалуйста молитва";
        if("👏".equals(emoji))words+=" аплодисменты хлопать";
        if("🚀".equals(emoji))words+=" ракета космос запуск";
        if("🎉".equals(emoji))words+=" праздник поздравление";
        if("☀️ 🌙 ⭐ ⚡ 🌈 ❄️".contains(emoji))words+=" природа погода солнце луна звезда";
        return words.contains(query);
    }

    private void renderEmojiGrid(LinearLayout grid,String[] emojis,Dialog dialog){
        grid.removeAllViews();
        LinearLayout line=null;
        int count=0;
        for(String emoji:emojis){
            if(line==null||count%8==0){
                line=new LinearLayout(getContext());line.setGravity(Gravity.CENTER);
                grid.addView(line,new LayoutParams(LayoutParams.MATCH_PARENT,dp(48)));
            }
            TextView choice=text(getContext(),emoji,textColor,24,false);
            choice.setGravity(Gravity.CENTER);
            choice.setContentDescription("Вставить "+emoji);
            choice.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,
                    Color.luminance(textColor)>.5f?0xFF2B3948:0xFFF0F2F5,12f));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(44),1f);
            cp.setMargins(dp(1),dp(1),dp(1),dp(1));line.addView(choice,cp);
            choice.setOnClickListener(v->insertEmoji(emoji,dialog));
            choice.setOnLongClickListener(v->{
                if(!showSkinTonePicker(emoji,dialog))return false;
                return true;
            });
            count++;
        }
    }

    private void insertEmoji(String emoji,Dialog picker){
        int startPos=Math.max(0,input.getSelectionStart());
        int endPos=Math.max(startPos,input.getSelectionEnd());
        input.getText().replace(startPos,endPos,emoji);
        input.setSelection(startPos+emoji.length());
        rememberRecentEmoji(emoji);
        if(picker!=null)picker.dismiss();
    }

    private boolean showSkinTonePicker(String emoji,Dialog picker){
        String[] supported={"👋","🤚","🖐️","✋","👌","🤌","🤏","✌️","🤞","🫰","🤟","🤘","🤙",
                "👈","👉","👆","👇","☝️","👍","👎","✊","👊","🤛","🤜","👏","🙌","👐","🤲","🤝","🙏","💪"};
        boolean found=false;
        for(String item:supported)if(item.equals(emoji)){found=true;break;}
        if(!found)return false;
        Dialog tones=new Dialog(getContext());
        tones.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER);
        row.setPadding(dp(6),dp(6),dp(6),dp(6));
        row.setBackground(roundBackground(panelLightColor,dp(24)));
        String[] modifiers={"🏻","🏼","🏽","🏾","🏿"};
        for(String modifier:modifiers){
            String base=emoji.replace("\uFE0F","");
            String variant=base+modifier+(emoji.contains("\uFE0F")?"\uFE0F":"");
            TextView option=text(getContext(),variant,textColor,27,false);
            option.setGravity(Gravity.CENTER);
            option.setBackground(SpecialgramUi.ripple(getContext(),0x2233B5E5,Color.TRANSPARENT,18f));
            row.addView(option,new LayoutParams(dp(48),dp(52)));
            option.setOnClickListener(v->{tones.dismiss();insertEmoji(variant,picker);});
        }
        tones.setContentView(row);
        Window window=tones.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        tones.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.dimAmount=.12f;params.width=WindowManager.LayoutParams.WRAP_CONTENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.CENTER;
            window.setAttributes(params);
        }
        return true;
    }

    private GradientDrawable roundBackground(int color,int radiusPx){
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color);drawable.setCornerRadius(radiusPx);return drawable;
    }

    private void showAttachments(View anchor){
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(getContext());
        sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(6),dp(10),dp(6),dp(12));
        GradientDrawable surface=new GradientDrawable();
        surface.setColor(0xF5263342);
        surface.setCornerRadii(new float[]{dp(24),dp(24),dp(24),dp(24),0,0,0,0});
        sheet.setBackground(surface);

        TextView handle=text(getContext(),"",0x66FFFFFF,4,false);
        GradientDrawable handleBg=new GradientDrawable();
        handleBg.setColor(0xFF7C8792);handleBg.setCornerRadius(dp(3));
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleParams=new LinearLayout.LayoutParams(dp(38),dp(5));
        handleParams.gravity=Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin=dp(12);
        sheet.addView(handle,handleParams);

        TextView title=text(getContext(),"Прикрепить",textColor,22,true);
        title.setPadding(dp(12),dp(4),dp(12),dp(14));
        sheet.addView(title,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));

        ScrollView scroll=new ScrollView(getContext());
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        LinearLayout options=new LinearLayout(getContext());
        options.setOrientation(VERTICAL);
        options.setPadding(dp(8),dp(2),dp(8),dp(8));
        addAttachmentOption(options,"▧","Фото","Галерея Specialgram",()->{
            dialog.dismiss();post(()->showGalleryPicker());
        });
        addAttachmentOption(options,"▶","Видео","Выбрать видео из памяти устройства",()->{
            dialog.dismiss();if(listener!=null)listener.onSendVideo();
        });
        addAttachmentOption(options,"♫","Музыка","Выбрать аудиофайл или музыкальную запись",()->{
            dialog.dismiss();if(listener!=null)listener.onSendMusic();
        });
        addAttachmentOption(options,"GIF","GIF-анимация","Отправить анимированное GIF-изображение",()->{
            dialog.dismiss();if(listener!=null)listener.onSendGif();
        });
        addAttachmentOption(options,"✦","Стикеры","Наборы, поиск, избранное и недавние стикеры",()->{
            dialog.dismiss();if(listener!=null)listener.onSendSticker();
        });
        addAttachmentOption(options,"▤","Файл или документ","Отправить файл без сжатия",()->{
            dialog.dismiss();if(listener!=null)listener.onSendDocument();
        });
        addAttachmentOption(options,"◉","Видеокружок","Записать и отправить видеосообщение кружком",()->{
            dialog.dismiss();if(listener!=null)listener.onRecordVideo();
        });
        addAttachmentOption(options,"□","Внешний вид видеокружка","Выбрать форму отображения видеосообщений",()->{
            dialog.dismiss();if(listener!=null)listener.onChooseVideoShape();
        });
        scroll.addView(options,new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        int available=(int)(getResources().getDisplayMetrics().heightPixels*.62f);
        sheet.addView(scroll,new LayoutParams(LayoutParams.MATCH_PARENT,
                Math.min(dp(590),Math.max(dp(300),available))));

        dialog.setContentView(sheet);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.dimAmount=.24f;
            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S){
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                params.setBlurBehindRadius(dp(18));
            }
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
            window.setNavigationBarColor(0xFF1E2A38);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private void addAttachmentOption(LinearLayout parent,String glyph,String title,String description,Runnable action){
        LinearLayout row=new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16),dp(6),dp(14),dp(6));
        row.setBackground(roundBackground(0xFF2C3948,dp(34)));
        row.setFocusable(true);
        row.setClickable(true);
        TextView icon=text(getContext(),glyph,0xFFA68BFF,"GIF".equals(glyph)?16:23,true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon,new LayoutParams(dp(46),dp(48)));
        LinearLayout labels=new LinearLayout(getContext());
        labels.setOrientation(VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=text(getContext(),title,0xFFF7F8FA,16,true);
        TextView detail=text(getContext(),description,0xFF9BA7B4,12,false);
        detail.setSingleLine(true);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(heading,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        LayoutParams detailParams=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        detailParams.topMargin=dp(2);
        labels.addView(detail,detailParams);
        LayoutParams labelsParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        labelsParams.leftMargin=dp(10);
        row.addView(labels,labelsParams);
        row.setOnClickListener(v->{if(action!=null)action.run();});
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,dp(66));
        rowParams.setMargins(0,dp(2),0,dp(2));
        parent.addView(row,rowParams);
    }

    private void showGalleryPicker(){
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet=new LinearLayout(getContext());
        sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(4),dp(9),dp(4),dp(6));
        GradientDrawable surface=new GradientDrawable();
        surface.setColor(0xF9080A0E);
        surface.setCornerRadii(new float[]{dp(24),dp(24),dp(24),dp(24),0,0,0,0});
        sheet.setBackground(surface);

        TextView handle=text(getContext(),"",0x66FFFFFF,4,false);
        GradientDrawable handleBg=new GradientDrawable();
        handleBg.setColor(0xFF62666D);handleBg.setCornerRadius(dp(3));
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleParams=new LinearLayout.LayoutParams(dp(38),dp(5));
        handleParams.gravity=Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin=dp(8);
        sheet.addView(handle,handleParams);

        GridView gallery=new GridView(getContext());
        gallery.setNumColumns(3);
        gallery.setHorizontalSpacing(dp(3));
        gallery.setVerticalSpacing(dp(3));
        gallery.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gallery.setSelector(android.R.color.transparent);
        gallery.setPadding(0,0,0,dp(4));
        int screenHeight=getResources().getDisplayMetrics().heightPixels;
        int galleryHeight=Math.min(dp(410),Math.max(dp(240),(int)(screenHeight*.43f)));
        sheet.addView(gallery,new LayoutParams(LayoutParams.MATCH_PARENT,galleryHeight));

        HorizontalScrollView dockScroll=new HorizontalScrollView(getContext());
        dockScroll.setHorizontalScrollBarEnabled(false);
        dockScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout dock=new LinearLayout(getContext());
        dock.setOrientation(HORIZONTAL);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setPadding(dp(6),dp(2),dp(6),dp(2));
        GradientDrawable dockSurface=new GradientDrawable();
        dockSurface.setColor(0xD91D2028);dockSurface.setCornerRadius(dp(32));
        dockSurface.setStroke(dp(1),0x22FFFFFF);dock.setBackground(dockSurface);
        dockScroll.setPadding(dp(8),0,dp(8),dp(4));
        addAttachmentDockItem(dock,"▧","Галерея",true,()->{
            dialog.dismiss();if(listener!=null)listener.onSendPhoto();
        });
        addAttachmentDockItem(dock,"▤","Файл",false,()->{
            dialog.dismiss();if(listener!=null)listener.onSendDocument();
        });
        addAttachmentDockItem(dock,"⌖","Геопозиция",false,()->{
            dialog.dismiss();if(listener!=null)listener.onSendLocation();
        });
        addAttachmentDockItem(dock,"▤","Статья",false,null);
        addAttachmentDockItem(dock,"♙","Контакт",false,()->{
            dialog.dismiss();if(listener!=null)listener.onSendContact();
        });
        addAttachmentDockItem(dock,"♫","Музыка",false,()->{
            dialog.dismiss();if(listener!=null)listener.onSendMusic();
        });
        addAttachmentDockItem(dock,"▶","Видео",false,()->{
            dialog.dismiss();if(listener!=null)listener.onSendVideo();
        });
        dockScroll.addView(dock,new HorizontalScrollView.LayoutParams(
                LayoutParams.WRAP_CONTENT,LayoutParams.MATCH_PARENT));
        sheet.addView(dockScroll,new LayoutParams(LayoutParams.MATCH_PARENT,dp(78)));

        dialog.setContentView(sheet);
        dialog.setCancelable(true);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.dimAmount=.16f;
            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S){
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                params.setBlurBehindRadius(dp(18));
            }
            params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
            window.setNavigationBarColor(Color.BLACK);
        }
        gallery.setAdapter(new AttachmentGalleryAdapter(dialog));
        loadRecentAttachmentPhotos(gallery,dialog);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private void addAttachmentDockItem(LinearLayout parent,String glyph,String title,
                                       boolean selected,Runnable action){
        LinearLayout item=new LinearLayout(getContext());
        item.setOrientation(VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(4),dp(2),dp(4),dp(2));
        LinearLayout.LayoutParams itemParams=new LinearLayout.LayoutParams(dp(82),dp(76));
        AttachmentDockGlyph icon=new AttachmentDockGlyph(getContext(),title,
                selected?0xFF5C91F5:Color.WHITE);
        icon.setContentDescription(title);
        if(selected){
            GradientDrawable selectedIcon=new GradientDrawable();
            selectedIcon.setColor(0xFF253B7D);selectedIcon.setCornerRadius(dp(19));
            icon.setBackground(selectedIcon);
        }
        item.addView(icon,new LayoutParams(dp(42),dp(42)));
        TextView caption=text(getContext(),title,selected?0xFF699AF7:Color.WHITE,11,true);
        caption.setGravity(Gravity.CENTER);
        caption.setSingleLine(true);
        item.addView(caption,new LayoutParams(LayoutParams.MATCH_PARENT,dp(22)));
        if(action!=null){
            item.setFocusable(true);item.setClickable(true);
            item.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,16f));
            item.setOnClickListener(v->action.run());
        }else item.setAlpha(.92f);
        parent.addView(item,itemParams);
    }

    private void loadRecentAttachmentPhotos(GridView gallery,Dialog owner){
        ATTACHMENT_PREVIEWS.execute(()->{
            ArrayList<Uri> recent=new ArrayList<>();
            Uri filesUri=MediaStore.Files.getContentUri("external");
            String[] projection={MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.MEDIA_TYPE};
            String selection=MediaStore.Files.FileColumns.MEDIA_TYPE+"=? OR "+
                    MediaStore.Files.FileColumns.MEDIA_TYPE+"=?";
            String[] selectionArgs={
                    String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE),
                    String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO)};
            try(Cursor cursor=getContext().getContentResolver().query(filesUri,projection,
                    selection,selectionArgs,MediaStore.Files.FileColumns.DATE_ADDED+" DESC")){
                if(cursor!=null){
                    int idColumn=cursor.getColumnIndex(MediaStore.Files.FileColumns._ID);
                    int typeColumn=cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE);
                    while(cursor.moveToNext()&&recent.size()<15){
                        if(idColumn<0||typeColumn<0)continue;
                        long id=cursor.getLong(idColumn);
                        int type=cursor.getInt(typeColumn);
                        Uri collection=type==MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                                ?MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                :MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                        recent.add(ContentUris.withAppendedId(collection,id));
                    }
                }
            }catch(SecurityException ignored){}catch(RuntimeException ignored){}
            ArrayList<Uri> result=recent;
            new Handler(Looper.getMainLooper()).post(()->{
                if(owner.isShowing()&&gallery.getWindowToken()!=null){
                    gallery.setAdapter(new AttachmentGalleryAdapter(owner,result));
                }
            });
        });
    }

    private final class AttachmentGalleryAdapter extends BaseAdapter{
        private final Dialog owner;
        private final ArrayList<Uri> photos;
        AttachmentGalleryAdapter(Dialog owner){this(owner,new ArrayList<>());}
        AttachmentGalleryAdapter(Dialog owner,ArrayList<Uri> photos){
            this.owner=owner;this.photos=photos;
        }
        @Override public int getCount(){return photos.size()+1;}
        @Override public Object getItem(int position){return position==0?null:photos.get(position-1);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int position,View convertView,ViewGroup parent){
            FrameLayout tile=convertView instanceof FrameLayout?(FrameLayout)convertView:new FrameLayout(getContext());
            int tileSize=getResources().getDisplayMetrics().widthPixels/3;
            tile.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1,tileSize));
            tile.setMinimumHeight(tileSize);
            tile.removeAllViews();
            tile.setBackgroundColor(position==0?0xFF050608:0xFF17191E);
            if(position==0){
                AttachmentCameraGlyph camera=new AttachmentCameraGlyph(getContext());
                camera.setContentDescription("Камера");
                tile.addView(camera,new FrameLayout.LayoutParams(-1,-1));
                tile.setOnClickListener(v->{
                    owner.dismiss();
                    if(listener!=null)listener.onCapturePhoto();
                });
                return tile;
            }
            if(position-1>=photos.size())return tile;
            Uri uri=photos.get(position-1);
            boolean video=uri.toString().contains("/video/media/");
            ImageView image=new ImageView(getContext());
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setTag(uri.toString());
            tile.addView(image,new FrameLayout.LayoutParams(-1,-1));
            if(video){
                TextView play=text(getContext(),"▶",Color.WHITE,11,true);
                play.setGravity(Gravity.CENTER);
                GradientDrawable playBg=new GradientDrawable();
                playBg.setColor(0xB8000000);playBg.setCornerRadius(dp(12));
                play.setBackground(playBg);
                FrameLayout.LayoutParams playParams=new FrameLayout.LayoutParams(dp(26),dp(24),
                        Gravity.RIGHT|Gravity.BOTTOM);
                playParams.setMargins(0,0,dp(5),dp(5));
                tile.addView(play,playParams);
            }
            tile.setOnClickListener(v->{
                owner.dismiss();
                if(listener!=null)listener.onSendMedia(uri,video);
            });
            ATTACHMENT_PREVIEWS.execute(()->{
                android.graphics.Bitmap bitmap=null;
                try{
                    if(Build.VERSION.SDK_INT>=29){
                        bitmap=getContext().getContentResolver().loadThumbnail(uri,
                                new android.util.Size(dp(150),dp(150)),null);
                    }else if(video){
                        long id=ContentUris.parseId(uri);
                        bitmap=MediaStore.Video.Thumbnails.getThumbnail(
                                getContext().getContentResolver(),id,
                                MediaStore.Video.Thumbnails.MINI_KIND,null);
                    }else{
                        long id=ContentUris.parseId(uri);
                        bitmap=MediaStore.Images.Thumbnails.getThumbnail(
                                getContext().getContentResolver(),id,
                                MediaStore.Images.Thumbnails.MINI_KIND,null);
                    }
                }catch(Exception ignored){}
                final android.graphics.Bitmap result=bitmap;
                if(result!=null)new Handler(Looper.getMainLooper()).post(()->{
                    if(owner.isShowing()&&uri.toString().equals(image.getTag())
                            &&image.getParent()!=null)image.setImageBitmap(result);
                    else if(!result.isRecycled())result.recycle();
                });
            });
            return tile;
        }
    }

    private void addAttachmentOption(LinearLayout parent,String glyph,String title,String subtitle,
                                     Runnable action,Dialog dialog){
        LinearLayout item=new LinearLayout(getContext());item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12),dp(6),dp(12),dp(6));item.setMinimumHeight(dp(72));
        item.setFocusable(true);item.setClickable(true);
        item.setBackground(SpecialgramUi.ripple(getContext(),
                Color.luminance(textColor)>.5f?0x22FFFFFF:0x18000000,
                Color.luminance(textColor)>.5f?0xFF2D3A49:0xFFE8EAED,30f));
        TextView icon=text(getContext(),glyph,accentColor,23,true);icon.setGravity(Gravity.CENTER);
        item.addView(icon,new LayoutParams(dp(48),dp(54)));
        LinearLayout labels=new LinearLayout(getContext());labels.setOrientation(VERTICAL);
        LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);lp.leftMargin=dp(6);
        item.addView(labels,lp);
        labels.addView(text(getContext(),title,textColor,15,true));
        labels.addView(text(getContext(),subtitle,mutedColor,12,false));
        item.setContentDescription(title+". "+subtitle);
        item.setOnClickListener(v->{dialog.dismiss();if(action!=null)action.run();});
        LayoutParams itemParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(72));
        itemParams.bottomMargin=dp(3);
        parent.addView(item,itemParams);
    }

    private final class AttachmentDockGlyph extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String title;
        private final int color;
        AttachmentDockGlyph(Context context,String title,int color){
            super(context);this.title=title;this.color=color;
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float d=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f;
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2f*d);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            if("Галерея".equals(title)){
                canvas.drawRoundRect(cx-9*d,cy-8*d,cx+9*d,cy+8*d,2*d,2*d,p);
                canvas.drawCircle(cx+4*d,cy-3*d,1.8f*d,p);
                path.moveTo(cx-7*d,cy+5*d);path.lineTo(cx-2*d,cy);
                path.lineTo(cx+1*d,cy+3*d);path.lineTo(cx+4*d,cy);
                path.lineTo(cx+7*d,cy+5*d);canvas.drawPath(path,p);
            }else if("Файл".equals(title)){
                path.moveTo(cx-6*d,cy-10*d);path.lineTo(cx+3*d,cy-10*d);
                path.lineTo(cx+8*d,cy-5*d);path.lineTo(cx+8*d,cy+10*d);
                path.lineTo(cx-6*d,cy+10*d);path.close();canvas.drawPath(path,p);
                canvas.drawLine(cx+3*d,cy-10*d,cx+3*d,cy-5*d,p);
                canvas.drawLine(cx+3*d,cy-5*d,cx+8*d,cy-5*d,p);
            }else if("Геопозиция".equals(title)){
                path.moveTo(cx,cy+10*d);
                path.cubicTo(cx-2*d,cy+6*d,cx-9*d,cy-1*d,cx-9*d,cy-6*d);
                path.cubicTo(cx-9*d,cy-17*d,cx+9*d,cy-17*d,cx+9*d,cy-6*d);
                path.cubicTo(cx+9*d,cy-1*d,cx+2*d,cy+6*d,cx,cy+10*d);
                canvas.drawPath(path,p);canvas.drawCircle(cx,cy-6*d,2.7f*d,p);
            }else if("Статья".equals(title)){
                canvas.drawRoundRect(cx-8*d,cy-10*d,cx+8*d,cy+10*d,2*d,2*d,p);
                canvas.drawLine(cx-4*d,cy-4*d,cx+4*d,cy-4*d,p);
                canvas.drawLine(cx-4*d,cy,cx+4*d,cy,p);
                canvas.drawLine(cx-4*d,cy+4*d,cx+2*d,cy+4*d,p);
            }else if("Контакт".equals(title)){
                canvas.drawCircle(cx,cy-5*d,4*d,p);
                canvas.drawArc(cx-9*d,cy-1*d,cx+9*d,cy+14*d,180f,180f,false,p);
            }else if("Музыка".equals(title)){
                canvas.drawLine(cx+5*d,cy-9*d,cx+5*d,cy+4*d,p);
                canvas.drawLine(cx+5*d,cy-9*d,cx-4*d,cy-6*d,p);
                canvas.drawLine(cx-4*d,cy-6*d,cx-4*d,cy+6*d,p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx-6*d,cy+6*d,3*d,p);
                canvas.drawCircle(cx+3*d,cy+4*d,3*d,p);
            }else if("Видео".equals(title)){
                path.moveTo(cx-6*d,cy-9*d);path.lineTo(cx+8*d,cy);
                path.lineTo(cx-6*d,cy+9*d);path.close();canvas.drawPath(path,p);
            }
        }
    }

    private final class AttachmentCameraGlyph extends View{
        private final Paint cameraPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        AttachmentCameraGlyph(Context context){super(context);}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float d=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f;
            cameraPaint.setColor(Color.WHITE);
            cameraPaint.setStyle(Paint.Style.STROKE);
            cameraPaint.setStrokeWidth(2.4f*d);
            cameraPaint.setStrokeCap(Paint.Cap.ROUND);
            cameraPaint.setStrokeJoin(Paint.Join.ROUND);
            RectF body=new RectF(cx-15*d,cy-9*d,cx+15*d,cy+11*d);
            canvas.drawRoundRect(body,3*d,3*d,cameraPaint);
            Path top=new Path();
            top.moveTo(cx-8*d,cy-9*d);top.lineTo(cx-5*d,cy-14*d);
            top.lineTo(cx+5*d,cy-14*d);top.lineTo(cx+8*d,cy-9*d);
            canvas.drawPath(top,cameraPaint);
            canvas.drawCircle(cx,cy+1*d,6*d,cameraPaint);
            canvas.drawCircle(cx+10*d,cy-4*d,1.3f*d,cameraPaint);
        }
    }

    private final class EmojiGlyph extends TextView {
        private final Paint emojiPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        EmojiGlyph(Context context){super(context);setText("");setGravity(Gravity.CENTER);}
        @Override protected void onDraw(Canvas canvas){
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            emojiPaint.setColor(getCurrentTextColor());
            emojiPaint.setStyle(Paint.Style.STROKE);
            emojiPaint.setStrokeWidth(1.8f*d);
            emojiPaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawCircle(cx,cy,dp(8),emojiPaint);
            emojiPaint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx-dp(3),cy-dp(2),dp(1),emojiPaint);
            canvas.drawCircle(cx+dp(3),cy-dp(2),dp(1),emojiPaint);
            emojiPaint.setStyle(Paint.Style.STROKE);
            canvas.drawArc(cx-dp(4),cy-dp(1),cx+dp(4),cy+dp(5),15f,150f,false,emojiPaint);
        }
    }

    private final class SendGlyph extends TextView {
        private final Paint sendPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path sendPath=new Path();
        SendGlyph(Context context){super(context);setText("");setGravity(Gravity.CENTER);}
        @Override protected void onDraw(Canvas canvas){
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            sendPaint.setColor(getCurrentTextColor());
            sendPaint.setStyle(Paint.Style.FILL);
            sendPath.reset();
            sendPath.moveTo(cx-9*d,cy-1*d);
            sendPath.lineTo(cx+9*d,cy-8*d);
            sendPath.cubicTo(cx+10*d,cy-8.5f*d,cx+10.5f*d,cy-8*d,cx+10*d,cy-6.5f*d);
            sendPath.lineTo(cx+3*d,cy+9*d);
            sendPath.cubicTo(cx+2.5f*d,cy+10*d,cx+1.5f*d,cy+9.5f*d,cx+1*d,cy+8*d);
            sendPath.lineTo(cx-1*d,cy+2*d);
            sendPath.lineTo(cx-6*d,cy+2*d);
            sendPath.cubicTo(cx-9*d,cy+2*d,cx-10*d,cy+0.5f*d,cx-9*d,cy-1*d);
            sendPath.close();
            canvas.drawPath(sendPath,sendPaint);
            sendPaint.setStyle(Paint.Style.STROKE);
            sendPaint.setStrokeWidth(1.35f*d);
            sendPaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx-1*d,cy+2*d,cx+5*d,cy-4*d,sendPaint);
        }
    }

    private final class RecordGlyph extends View {
        private final Paint glyphPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        private boolean videoMode;
        RecordGlyph(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        void setMode(boolean video){videoMode=video;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            glyphPaint.setColor(color);
            glyphPaint.setStyle(Paint.Style.STROKE);
            glyphPaint.setStrokeWidth(2f*d);
            glyphPaint.setStrokeCap(Paint.Cap.ROUND);
            glyphPaint.setStrokeJoin(Paint.Join.ROUND);
            if(videoMode){RectF body=new RectF(cx-7*d,cy-5*d,cx+3*d,cy+5*d);canvas.drawRoundRect(body,2*d,2*d,glyphPaint);Path lens=new Path();lens.moveTo(cx+3*d,cy-2.5f*d);lens.lineTo(cx+8*d,cy-5*d);lens.lineTo(cx+8*d,cy+5*d);lens.lineTo(cx+3*d,cy+2.5f*d);lens.close();canvas.drawPath(lens,glyphPaint);}else{RectF capsule=new RectF(cx-4*d,cy-9*d,cx+4*d,cy+3*d);canvas.drawRoundRect(capsule,4*d,4*d,glyphPaint);canvas.drawArc(cx-7*d,cy-4*d,cx+7*d,cy+10*d,0f,180f,false,glyphPaint);canvas.drawLine(cx,cy+10*d,cx,cy+13*d,glyphPaint);canvas.drawLine(cx-4*d,cy+13*d,cx+4*d,cy+13*d,glyphPaint);}
        }
    }

    private final class AttachmentGlyph extends View {
        private final Paint glyphPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path=new Path();
        private int color;
        AttachmentGlyph(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            glyphPaint.setColor(color);
            glyphPaint.setStyle(Paint.Style.STROKE);
            glyphPaint.setStrokeWidth(2f*d);
            glyphPaint.setStrokeCap(Paint.Cap.ROUND);
            glyphPaint.setStrokeJoin(Paint.Join.ROUND);
            path.reset();
            path.moveTo(cx+5*d,cy-7*d);
            path.cubicTo(cx+10*d,cy-3*d,cx+8*d,cy+1*d,cx+5*d,cy+4*d);
            path.lineTo(cx-2*d,cy+11*d);
            path.cubicTo(cx-7*d,cy+15*d,cx-13*d,cy+9*d,cx-8*d,cy+4*d);
            path.lineTo(cx+1*d,cy-5*d);
            path.cubicTo(cx+4*d,cy-8*d,cx+8*d,cy-4*d,cx+5*d,cy-1*d);
            path.lineTo(cx-3*d,cy+7*d);
            canvas.drawPath(path,glyphPaint);
            glyphPaint.setStyle(Paint.Style.FILL);
        }
    }

    private GradientDrawable round(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setShape(GradientDrawable.OVAL);return d;}
    private TextView text(Context c,String value,int color,int size,boolean bold){
        TextView v=new TextView(c);v.setText(value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
