package com.dikster.specialgram;

import android.content.Context;
import android.app.Dialog;
import android.os.Build;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Switch;
import android.content.res.ColorStateList;

/** Native conversation header with profile access and chat actions. */
public final class NativeConversationHeaderView extends LinearLayout {
    public interface Listener {
        void onBack();
        void onOpenProfile();
        void onSearch();
        void onClearHistory();
        void onToggleAnimated();
        default void onMuteForSeconds(int seconds) { }
        default void onStartCall() { onOpenProfile(); }
        default void onDeleteChat(TgChat chat) { }
    }
    private final ArrowGlyph back;
    private final MoreGlyph menu;
    private final TextView title, status;
    private final CallGlyph call;
    private final TextView premiumMark;
    private final NativeAvatarView avatar;
    private Listener listener;
    private boolean animatedMode;
    private int textColor, mutedColor, accentColor, panelColor;

    public NativeConversationHeaderView(Context context,TgChat chat,TgProfile profile,
            boolean animated,int text,int muted,int accent,int panel,Listener listener) {
        super(context);
        setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(8),dp(2),dp(8),dp(2));
        setBackgroundColor(Color.TRANSPARENT);

        back=new ArrowGlyph(context,text);
        back.setContentDescription("Назад");
        back.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,panel,28f));
        SpecialgramUi.ensureTouchTarget(back,48);
        LayoutParams backParams=new LayoutParams(dp(48),dp(52));
        backParams.rightMargin=dp(2);
        addView(back,backParams);

        LinearLayout capsule=new LinearLayout(context);
        capsule.setOrientation(HORIZONTAL);capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(0,0,0,0);
        capsule.setBackgroundColor(Color.TRANSPARENT);
        capsule.setClipToPadding(false);
        LayoutParams capsuleParams=new LayoutParams(0,dp(52),1f);
        capsuleParams.rightMargin=dp(6);
        addView(capsule,capsuleParams);

        avatar=new NativeAvatarView(context,"","",chat.getId(),40,false,false,false,panel);
        capsule.addView(avatar,new LayoutParams(dp(40),dp(40)));
        LinearLayout labels=new LinearLayout(context);labels.setOrientation(VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);lp.leftMargin=dp(8);
        capsule.addView(labels,lp);
        title=new FadingTextView(context);
        title.setTextColor(text);title.setTextSize(16);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setSingleLine(true);title.setIncludeFontPadding(false);
        status=text(context,"",muted,12,false);status.setSingleLine(true);
        status.setIncludeFontPadding(false);
        labels.addView(title,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        labels.addView(status,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));

        premiumMark=text(context,"✦",Color.WHITE,14,true);
        premiumMark.setBackground(roundBackground(accent,14f));
        premiumMark.setGravity(Gravity.CENTER);
        premiumMark.setVisibility(GONE);
        LayoutParams premiumParams=new LayoutParams(dp(26),dp(26));
        premiumParams.leftMargin=dp(4);capsule.addView(premiumMark,premiumParams);

        LinearLayout actions=new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);actions.setGravity(Gravity.CENTER);
        actions.setBackgroundColor(Color.TRANSPARENT);
        LayoutParams actionsParams=new LayoutParams(dp(92),dp(52));
        addView(actions,actionsParams);

        call=new CallGlyph(context,text);
        call.setContentDescription("Позвонить");
        call.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,panel,28f));
        SpecialgramUi.ensureTouchTarget(call,42);
        LayoutParams callParams=new LayoutParams(dp(42),dp(48));callParams.rightMargin=dp(4);
        actions.addView(call,callParams);
        menu=new MoreGlyph(context,text);
        menu.setContentDescription("Действия чата");
        menu.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,panel,28f));
        SpecialgramUi.ensureTouchTarget(menu,42);
        actions.addView(menu,new LayoutParams(dp(42),dp(48)));

        back.setOnClickListener(v->{if(this.listener!=null)this.listener.onBack();});
        setOnClickListener(v->{if(this.listener!=null)this.listener.onOpenProfile();});
        call.setOnClickListener(v->{if(this.listener!=null)this.listener.onStartCall();});
        menu.setOnClickListener(this::showMenu);
        update(chat,profile,animated,text,muted,accent,panel,listener);
    }

    private GradientDrawable roundBackground(int color,float radiusDp){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1),0x24FFFFFF);return d;
    }

    public void update(TgChat chat,TgProfile profile,boolean animated,int text,int muted,
                       int accent,int panel,Listener callback) {
        listener=callback;animatedMode=animated;textColor=text;mutedColor=muted;
        accentColor=accent;panelColor=panel;
        String name=profile!=null&&!empty(profile.getName())?profile.getName():chat.getTitle();
        if(empty(name)&&profile!=null&&!empty(profile.getPhone()))name=profile.getPhone();
        String path=profile!=null&&!empty(profile.getAvatarPath())?profile.getAvatarPath():chat.getAvatarPath();
        boolean online=profile!=null?profile.isOnline():chat.isOnline();
        String chatStatus=chat.getStatus();
        boolean chatActivity=chatStatus!=null&&(chatStatus.startsWith("печатает")
                ||chatStatus.startsWith("записывает")||chatStatus.startsWith("отправляет")
                ||chatStatus.startsWith("выбирает"));
        String presence=chatActivity?chatStatus
                :profile!=null&&!empty(profile.getStatus())?profile.getStatus():chatStatus;
        if(online&&!chatActivity)presence="в сети";
        else if(!chatActivity&&!empty(presence))
            presence=presence.replaceFirst("(?i)^был\\(а\\)\\s*","был(а) ");
        title.setText(name);status.setText(presence==null?"":presence);
        premiumMark.setVisibility(profile!=null&&profile.isPremium()?VISIBLE:GONE);
        premiumMark.setBackground(roundBackground(accentColor,14f));
        status.setVisibility(empty(presence)?GONE:VISIBLE);
        status.setTextColor(chatActivity?accentColor:mutedColor);
        status.setTypeface(Typeface.create(chatActivity?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        title.setTextColor(textColor);back.setColor(textColor);menu.setColor(textColor);call.setColor(textColor);
        avatar.update(path,first(name),chat.getId(),40,online,
                chat.getHasStory(),!chat.getHasUnviewedStory(),panelColor);
        avatar.setContentDescription("Открыть профиль: "+name);
        premiumMark.setContentDescription(profile!=null&&profile.isPremium()?"Telegram Premium":"");
        setContentDescription("Открыть профиль: "+name+(empty(presence)?"":", "+presence));
    }

    private boolean soundMuted=false;

    /** Compact graphite action popup matching the agreed Telegram-like layout. */
    private void showMenu(View anchor) {
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout menuRoot=new LinearLayout(getContext());
        menuRoot.setOrientation(VERTICAL);
        menuRoot.setPadding(dp(6),dp(6),dp(6),dp(6));
        menuRoot.setBackground(roundBackground(Color.luminance(textColor)>.5f?0xD929292F:0xF5F4F5F7,20f));

        addNotificationRow(menuRoot,dialog);
        View separator=new View(getContext());
        separator.setBackgroundColor(Color.luminance(panelColor)>.5f?0xFFD5D8DB:0xFF454A4F);
        LayoutParams sep=new LayoutParams(LayoutParams.MATCH_PARENT,dp(1));
        sep.topMargin=dp(5);sep.bottomMargin=dp(5);
        menuRoot.addView(separator,sep);

        addMenuAction(menuRoot,"⌕","Поиск",()->{
            dialog.dismiss();if(listener!=null)listener.onSearch();
        },false);
        addMenuAction(menuRoot,"▧","Изменить обои",()->{
            dialog.dismiss();showWallpaperSheet();
        },false);
        addMenuAction(menuRoot,"⌁","Очистить историю",()->{
            dialog.dismiss();if(listener!=null)listener.onClearHistory();
        },false);
        addMenuAction(menuRoot,"⌫","Удалить чат",()->{
            dialog.dismiss();
            if(listener!=null)listener.onDeleteChat(chat);
        },true);
        // Keep Telegram's five core actions contiguous and in the reference order.
        // Specialgram's optional sending mode is isolated below them as an extension.
        View extensionDivider=new View(getContext());
        extensionDivider.setBackgroundColor(Color.luminance(panelColor)>.5f?0xFFD5D8DB:0xFF454A4F);
        LayoutParams extensionSep=new LayoutParams(LayoutParams.MATCH_PARENT,dp(1));
        extensionSep.topMargin=dp(5);extensionSep.bottomMargin=dp(5);
        menuRoot.addView(extensionDivider,extensionSep);
        addGradualSendToggle(menuRoot);

        dialog.setContentView(menuRoot);dialog.setCancelable(true);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S){
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                params.setBlurBehindRadius(dp(22));
            }
            params.dimAmount=.10f;params.width=Math.min(dp(280),getResources().getDisplayMetrics().widthPixels-dp(16));params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.TOP|Gravity.RIGHT;params.x=dp(8);params.y=dp(64);
            window.setAttributes(params);window.setLayout(params.width,WindowManager.LayoutParams.WRAP_CONTENT);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(menuRoot);
    }

    private void addGradualSendToggle(LinearLayout parent){
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(8),0,dp(10),0);
        row.setMinimumHeight(dp(50));
        TextView glyph=text(getContext(),"⇄",textColor,19,true);glyph.setGravity(Gravity.CENTER);
        row.addView(glyph,new LayoutParams(dp(34),dp(48)));
        TextView label=text(getContext(),"Постепенная отправка",textColor,15,false);
        LayoutParams labelLp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        labelLp.leftMargin=dp(10);row.addView(label,labelLp);
        Switch lever=new Switch(getContext());
        lever.setShowText(false);
        lever.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{0xFFFFFFFF,0xFFB8BDC2}));
        lever.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{0xFF7C8792,0xFF555B61}));
        lever.setChecked(animatedMode);
        row.addView(lever,new LayoutParams(LayoutParams.WRAP_CONTENT,dp(48)));
        lever.setOnCheckedChangeListener((button,checked)->{
            if(checked!=animatedMode&&listener!=null)listener.onToggleAnimated();
            animatedMode=checked;
        });
        row.setContentDescription("Постепенная отправка");
        parent.addView(row,new LayoutParams(LayoutParams.MATCH_PARENT,dp(50)));
    }

    private void addNotificationRow(LinearLayout parent,Dialog owner){
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(50));
        row.setPadding(dp(10),0,dp(8),0);
        row.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,14f));
        MenuGlyphView sound=new MenuGlyphView(getContext(),"♫",textColor);
        sound.setMuted(soundMuted);
        sound.setContentDescription(soundMuted?"Включить звук":"Выключить звук");
        row.addView(sound,new LayoutParams(dp(34),dp(48)));
        TextView label=text(getContext(),"Уведомления",textColor,15,false);
        LayoutParams labelParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        labelParams.leftMargin=dp(8);row.addView(label,labelParams);
        TextView arrow=text(getContext(),"›",mutedColor,24,false);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow,new LayoutParams(dp(28),dp(48)));
        sound.setOnClickListener(v->{soundMuted=!soundMuted;sound.setMuted(soundMuted);
            sound.setContentDescription(soundMuted?"Включить звук":"Выключить звук");});
        label.setOnClickListener(v->{owner.dismiss();showNotificationSettingsSheet();});
        arrow.setOnClickListener(v->{owner.dismiss();showNotificationSettingsSheet();});
        row.setOnClickListener(v->{owner.dismiss();showNotificationSettingsSheet();});
        parent.addView(row,new LayoutParams(LayoutParams.MATCH_PARENT,dp(50)));
    }

    private void showNotificationSettingsSheet(){
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(getContext());panel.setOrientation(VERTICAL);
        panel.setPadding(dp(18),dp(12),dp(18),dp(14));panel.setBackground(roundBackground(panelColor,28f));
        TextView heading=text(getContext(),"Уведомления и звук",textColor,17,true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(heading,new LayoutParams(LayoutParams.MATCH_PARENT,dp(46)));
        addMenuAction(panel,"♫","Звук уведомлений",()->{soundMuted=!soundMuted;},false);
        addMenuAction(panel,"◷","Выключить на время",()->{dialog.dismiss();showMuteDurationSheet();},false);
        addMenuAction(panel,"⌁","Настроить уведомления",()->{},false);
        showBottomDialog(dialog,panel);
    }

    private void showWallpaperSheet(){
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(getContext());panel.setOrientation(VERTICAL);
        panel.setPadding(dp(16),dp(12),dp(16),dp(16));panel.setBackground(roundBackground(panelColor,28f));

        LinearLayout top=new LinearLayout(getContext());top.setGravity(Gravity.CENTER_VERTICAL);
        TextView close=text(getContext(),"×",Color.WHITE,26,false);close.setGravity(Gravity.CENTER);
        close.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,24f));
        top.addView(close,new LayoutParams(dp(42),dp(48)));
        TextView title=text(getContext(),"Выбрать тему",Color.WHITE,17,true);
        LayoutParams titleLp=new LayoutParams(0,dp(48),1f);titleLp.leftMargin=dp(8);
        top.addView(title,titleLp);
        LinearLayout modes=new LinearLayout(getContext());modes.setGravity(Gravity.CENTER);modes.setOrientation(HORIZONTAL);
        TextView sun=text(getContext(),"☼",Color.WHITE,23,true);sun.setGravity(Gravity.CENTER);
        TextView moon=text(getContext(),"☾",Color.WHITE,23,true);moon.setGravity(Gravity.CENTER);
        modes.addView(sun,new LayoutParams(dp(38),dp(44)));modes.addView(moon,new LayoutParams(dp(38),dp(44)));
        top.addView(modes,new LayoutParams(dp(76),dp(48)));
        panel.addView(top,new LayoutParams(LayoutParams.MATCH_PARENT,dp(48)));
        close.setOnClickListener(v->dialog.dismiss());
        sun.setOnClickListener(v->{sun.setAlpha(1f);moon.setAlpha(.48f);});
        moon.setOnClickListener(v->{moon.setAlpha(1f);sun.setAlpha(.48f);});

        HorizontalScrollView themesScroll=new HorizontalScrollView(getContext());
        themesScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout themes=new LinearLayout(getContext());themes.setOrientation(HORIZONTAL);
        String[] names={"По теме","Графит","Ночь","Север","Градиент","Радуга"};
        int[] colors={0xFF34383D,0xFF25292E,0xFF171B24,0xFF34424A,0xFF48516A,0xFF56436B};
        for(int i=0;i<names.length;i++){
            LinearLayout card=new LinearLayout(getContext());card.setOrientation(VERTICAL);
            card.setGravity(Gravity.CENTER);card.setPadding(dp(8),dp(8),dp(8),dp(8));
            GradientDrawable bg=roundBackground(colors[i],28f);card.setBackground(bg);
            TextView preview=text(getContext(),"Aa",Color.WHITE,19,true);preview.setGravity(Gravity.CENTER);
            card.addView(preview,new LayoutParams(LayoutParams.MATCH_PARENT,dp(54)));
            TextView name=text(getContext(),names[i],Color.WHITE,11,false);name.setGravity(Gravity.CENTER);
            card.addView(name,new LayoutParams(LayoutParams.MATCH_PARENT,dp(24)));
            LayoutParams cardLp=new LayoutParams(dp(82),dp(104));cardLp.rightMargin=dp(8);
            themes.addView(card,cardLp);
        }
        themesScroll.addView(themes,new HorizontalScrollView.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        LayoutParams scrollLp=new LayoutParams(LayoutParams.MATCH_PARENT,dp(112));scrollLp.topMargin=dp(12);
        panel.addView(themesScroll,scrollLp);
        TextView gallery=text(getContext(),"▧   Выбрать обои из галереи",Color.WHITE,15,false);
        gallery.setGravity(Gravity.CENTER_VERTICAL);gallery.setPadding(dp(12),0,dp(12),0);
        gallery.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,14f));
        LayoutParams galleryLp=new LayoutParams(LayoutParams.MATCH_PARENT,dp(52));galleryLp.topMargin=dp(10);
        panel.addView(gallery,galleryLp);
        gallery.setOnClickListener(v->dialog.dismiss());
        showBottomDialog(dialog,panel);
    }

    private void showBottomDialog(Dialog dialog,LinearLayout panel){
        dialog.setContentView(panel);dialog.setCancelable(true);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams p=window.getAttributes();p.dimAmount=.24f;
            p.width=WindowManager.LayoutParams.MATCH_PARENT;p.height=WindowManager.LayoutParams.WRAP_CONTENT;
            p.gravity=Gravity.BOTTOM;window.setAttributes(p);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);}
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(panel);
    }

    private void showMuteDurationSheet(){
        Dialog picker=new Dialog(getContext());
        picker.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(getContext());panel.setOrientation(VERTICAL);
        panel.setPadding(dp(20),dp(18),dp(20),dp(18));
        panel.setBackground(roundBackground(0xFF20211E,28f));
        TextView heading=text(getContext(),"Выключить уведомления на...",Color.WHITE,17,true);
        heading.setGravity(Gravity.CENTER);
        LayoutParams headingParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(44));
        headingParams.bottomMargin=dp(8);panel.addView(heading,headingParams);

        android.widget.NumberPicker wheel=new android.widget.NumberPicker(getContext());
        String[] durations={"30 минут","1 час","2 часа","4 часа","8 часов","12 часов","1 день","2 дня","1 неделя"};
        wheel.setMinValue(0);wheel.setMaxValue(durations.length-1);wheel.setDisplayedValues(durations);
        wheel.setWrapSelectorWheel(true);
        wheel.setDescendantFocusability(android.widget.NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        panel.addView(wheel,new LayoutParams(LayoutParams.MATCH_PARENT,dp(190)));
        View dividerTop=new View(getContext());dividerTop.setBackgroundColor(0xFF2797E8);
        LayoutParams dividerParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(2));
        dividerParams.topMargin=dp(2);dividerParams.bottomMargin=dp(2);panel.addView(dividerTop,dividerParams);
        View dividerBottom=new View(getContext());dividerBottom.setBackgroundColor(0xFF2797E8);
        panel.addView(dividerBottom,new LayoutParams(LayoutParams.MATCH_PARENT,dp(2)));
        TextView confirm=text(getContext(),"Готово",0xFF4AA8F0,16,true);
        confirm.setGravity(Gravity.CENTER);
        confirm.setBackground(SpecialgramUi.ripple(getContext(),0x223AA5F5,Color.TRANSPARENT,24f));
        LayoutParams confirmParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(48));
        confirmParams.topMargin=dp(8);panel.addView(confirm,confirmParams);
        confirm.setOnClickListener(v->{
            int[] seconds={1800,3600,7200,14400,28800,43200,86400,172800,604800};
            if(listener!=null)listener.onMuteForSeconds(seconds[wheel.getValue()]);
            picker.dismiss();
        });
        picker.setContentView(panel);picker.setCancelable(true);
        Window window=picker.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        picker.show();
        if(window!=null){window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.38f;
            params.width=WindowManager.LayoutParams.MATCH_PARENT;params.height=WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity=Gravity.BOTTOM;window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);}
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(panel);
    }

    private void addMenuAction(LinearLayout parent,String glyph,String title,Runnable action,boolean arrow){
        LinearLayout item=new LinearLayout(getContext());
        item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(dp(8),0,dp(10),0);
        item.setMinimumHeight(dp(50));item.setFocusable(true);item.setClickable(true);
        item.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,Color.TRANSPARENT,12f));
        MenuGlyphView icon=new MenuGlyphView(getContext(),glyph,textColor);
        item.addView(icon,new LayoutParams(dp(34),dp(50)));
        TextView label=text(getContext(),title,textColor,16,false);
        LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);lp.leftMargin=dp(10);
        item.addView(label,lp);
        if(arrow){TextView chevron=text(getContext(),"›",mutedColor,22,false);
            item.addView(chevron,new LayoutParams(dp(24),dp(48)));}
        item.setContentDescription(title);
        if(action!=null)item.setOnClickListener(v->action.run());
        parent.addView(item,new LayoutParams(LayoutParams.MATCH_PARENT,dp(50)));
    }

    private final class MenuGlyphView extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String glyph;
        private int color;
        private boolean muted;
        MenuGlyphView(Context context,String glyph,int color){
            super(context);this.glyph=glyph;this.color=color;
            setContentDescription(glyph);
        }
        void setMuted(boolean value){muted=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float d=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f;
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2f*d);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            if("♫".equals(glyph)){
                android.graphics.Path speaker=new android.graphics.Path();
                speaker.moveTo(cx-9*d,cy-4*d);speaker.lineTo(cx-4*d,cy-4*d);
                speaker.lineTo(cx+2*d,cy-9*d);speaker.lineTo(cx+2*d,cy+9*d);
                speaker.lineTo(cx-4*d,cy+4*d);speaker.lineTo(cx-9*d,cy+4*d);
                speaker.close();canvas.drawPath(speaker,p);
                if(!muted){
                    canvas.drawArc(cx-1*d,cy-8*d,cx+10*d,cy+8*d,-55f,110f,false,p);
                    canvas.drawArc(cx-4*d,cy-12*d,cx+15*d,cy+12*d,-55f,110f,false,p);
                }else{
                    canvas.drawLine(cx+5*d,cy-5*d,cx+12*d,cy+5*d,p);
                    canvas.drawLine(cx+12*d,cy-5*d,cx+5*d,cy+5*d,p);
                }
            }else if("⌕".equals(glyph)){
                canvas.drawCircle(cx-2*d,cy-2*d,6*d,p);
                canvas.drawLine(cx+3*d,cy+3*d,cx+10*d,cy+10*d,p);
            }else if("▧".equals(glyph)){
                canvas.drawRoundRect(cx-9*d,cy-9*d,cx+9*d,cy+9*d,2*d,2*d,p);
                canvas.drawCircle(cx+4*d,cy-4*d,1.8f*d,p);
                android.graphics.Path mountain=new android.graphics.Path();
                mountain.moveTo(cx-7*d,cy+6*d);mountain.lineTo(cx-2*d,cy);
                mountain.lineTo(cx+1*d,cy+3*d);mountain.lineTo(cx+4*d,cy);
                mountain.lineTo(cx+7*d,cy+6*d);canvas.drawPath(mountain,p);
            }else if("⌁".equals(glyph)){
                canvas.drawLine(cx-5*d,cy-10*d,cx+5*d,cy+1*d,p);
                canvas.drawLine(cx+5*d,cy+1*d,cx+1*d,cy+6*d,p);
                android.graphics.Path bristles=new android.graphics.Path();
                bristles.moveTo(cx-1*d,cy+5*d);bristles.lineTo(cx+7*d,cy+12*d);
                bristles.lineTo(cx+11*d,cy+7*d);bristles.lineTo(cx+5*d,cy);
                bristles.close();canvas.drawPath(bristles,p);
                canvas.drawLine(cx+1*d,cy+7*d,cx+5*d,cy+3*d,p);
                canvas.drawLine(cx+4*d,cy+10*d,cx+8*d,cy+6*d,p);
            }else if("⌫".equals(glyph)){
                android.graphics.Path bin=new android.graphics.Path();
                bin.moveTo(cx-7*d,cy-5*d);bin.lineTo(cx-5*d,cy+9*d);
                bin.quadTo(cx,cy+11*d,cx+5*d,cy+9*d);bin.lineTo(cx+7*d,cy-5*d);
                canvas.drawPath(bin,p);
                canvas.drawLine(cx-10*d,cy-8*d,cx+10*d,cy-8*d,p);
                canvas.drawLine(cx-3*d,cy-11*d,cx+3*d,cy-11*d,p);
                canvas.drawLine(cx-2*d,cy-1*d,cx-1*d,cy+6*d,p);
                canvas.drawLine(cx+2*d,cy-1*d,cx+1*d,cy+6*d,p);
            }else{
                canvas.drawCircle(cx,cy,7*d,p);
            }
        }
    }

    private final class ArrowGlyph extends View {
        private final Paint glyphPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        ArrowGlyph(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            glyphPaint.setColor(color);
            glyphPaint.setStyle(Paint.Style.STROKE);
            glyphPaint.setStrokeWidth(dp(2));
            glyphPaint.setStrokeCap(Paint.Cap.ROUND);
            glyphPaint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawLine(cx+dp(8),cy,cx-dp(8),cy,glyphPaint);
            canvas.drawLine(cx-dp(8),cy,cx-dp(1),cy-dp(7),glyphPaint);
            canvas.drawLine(cx-dp(8),cy,cx-dp(1),cy+dp(7),glyphPaint);
            glyphPaint.setStyle(Paint.Style.FILL);
        }
    }

    private final class MoreGlyph extends View {
        private final Paint glyphPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        MoreGlyph(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            glyphPaint.setColor(color);
            glyphPaint.setStyle(Paint.Style.FILL);
            float radius=dp(1.7f);
            canvas.drawCircle(cx,cy-dp(6),radius,glyphPaint);
            canvas.drawCircle(cx,cy,radius,glyphPaint);
            canvas.drawCircle(cx,cy+dp(6),radius,glyphPaint);
        }
    }

    private final class CallGlyph extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        CallGlyph(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2.2f));
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            android.graphics.Path path=new android.graphics.Path();
            path.moveTo(cx-dp(7),cy-dp(9));
            path.cubicTo(cx-dp(9),cy-dp(7),cx-dp(5),cy+dp(4),cx+dp(6),cy+dp(8));
            path.lineTo(cx+dp(9),cy+dp(4));
            path.lineTo(cx+dp(4),cy);
            path.lineTo(cx+dp(1),cy+dp(3));
            path.cubicTo(cx-dp(2),cy+dp(2),cx-dp(4),cy, cx-dp(5),cy-dp(3));
            path.lineTo(cx-dp(2),cy-dp(6));
            path.close();
            canvas.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        }
    }

    private final class FadingTextView extends TextView {
        private final Paint mask=new Paint(Paint.ANTI_ALIAS_FLAG);
        FadingTextView(Context context){super(context);setLayerType(View.LAYER_TYPE_HARDWARE,null);}
        @Override protected void onDraw(Canvas canvas){
            int save=canvas.saveLayer(0,0,getWidth(),getHeight(),null);
            super.onDraw(canvas);
            float fade=Math.min(dp(24),getWidth()*.35f);
            if(getWidth()>0&&fade>0){
                mask.setShader(new android.graphics.LinearGradient(getWidth()-fade,0,getWidth(),0,
                        new int[]{Color.WHITE,0x00FFFFFF},new float[]{0f,1f},android.graphics.Shader.TileMode.CLAMP));
                mask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
                canvas.drawRect(getWidth()-fade,0,getWidth(),getHeight(),mask);
                mask.setXfermode(null);mask.setShader(null);
            }
            canvas.restoreToCount(save);
        }
    }

    private TextView text(Context c,String value,int color,int size,boolean bold){
        TextView v=new TextView(c);v.setText(value);v.setTextColor(color);v.setTextSize(size);
        v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
    }
    private String first(String value){return value==null||value.isEmpty()?"?":value.substring(0,1).toUpperCase();}
    private boolean empty(String value){return value==null||value.trim().isEmpty();}
    private float dp(float value){return value*getResources().getDisplayMetrics().density;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
