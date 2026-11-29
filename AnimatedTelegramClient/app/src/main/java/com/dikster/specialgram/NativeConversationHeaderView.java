package com.dikster.specialgram;

import android.content.Context;
import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

/** Native conversation header with profile access and chat actions. */
public final class NativeConversationHeaderView extends LinearLayout {
    public interface Listener {
        void onBack();
        void onOpenProfile();
        void onSearch();
        void onClearHistory();
        void onToggleAnimated();
        default void onMuteForSeconds(int seconds) { }
    }
    private final ArrowGlyph back;
    private final MoreGlyph menu;
    private final TextView title, status;
    private final SearchGlyph search;
    private final NativeAvatarView avatar;
    private Listener listener;
    private boolean animatedMode;
    private int textColor, mutedColor, accentColor, panelColor;

    public NativeConversationHeaderView(Context context,TgChat chat,TgProfile profile,
            boolean animated,int text,int muted,int accent,int panel,Listener listener) {
        super(context);
        setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(10),dp(5),dp(10),dp(5));
        setBackgroundColor(Color.TRANSPARENT);

        back=new ArrowGlyph(context,accent);
        back.setContentDescription("Назад");
        back.setBackground(roundBackground(0xFF2C2D29,24f));
        SpecialgramUi.ensureTouchTarget(back,44);
        LayoutParams backParams=new LayoutParams(dp(44),dp(44));
        backParams.rightMargin=dp(7);
        addView(back,backParams);

        LinearLayout capsule=new LinearLayout(context);
        capsule.setOrientation(HORIZONTAL);capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(dp(10),dp(5),dp(4),dp(5));
        capsule.setBackground(roundBackground(panel,28f));
        capsule.setClipToOutline(true);
        addView(capsule,new LayoutParams(0,dp(54),1f));

        avatar=new NativeAvatarView(context,"","",chat.getId(),40,false,false,false,panel);
        capsule.addView(avatar,new LayoutParams(dp(40),dp(40)));
        LinearLayout labels=new LinearLayout(context);labels.setOrientation(VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);lp.leftMargin=dp(9);
        capsule.addView(labels,lp);
        title=text(context,"",text,16,true);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));title.setSingleLine(true);
        title.setIncludeFontPadding(false);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status=text(context,"",muted,12,false);status.setSingleLine(true);
        status.setIncludeFontPadding(false);status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(title);labels.addView(status);

        search=new SearchGlyph(context,text);
        search.setContentDescription("Поиск по переписке");
        SpecialgramUi.ensureTouchTarget(search,42);
        search.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,22f));
        capsule.addView(search,new LayoutParams(dp(42),dp(44)));
        search.setOnClickListener(v->{if(this.listener!=null)this.listener.onSearch();});
        menu=new MoreGlyph(context,text);
        menu.setContentDescription("Действия чата");
        SpecialgramUi.ensureTouchTarget(menu,42);
        menu.setBackground(SpecialgramUi.ripple(context,0x2233B5E5,Color.TRANSPARENT,22f));
        capsule.addView(menu,new LayoutParams(dp(38),dp(44)));
        back.setOnClickListener(v->{if(this.listener!=null)this.listener.onBack();});
        setOnClickListener(v->{if(this.listener!=null)this.listener.onOpenProfile();});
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
        String presence=profile!=null&&!empty(profile.getStatus())?profile.getStatus():chat.getStatus();
        if(online)presence="в сети";
        else if(!empty(presence))presence=presence.replaceFirst("(?i)^был\\(а\\)\\s*","был(а) ");
        title.setText(name);status.setText(presence==null?"":presence);
        status.setVisibility(empty(presence)?GONE:VISIBLE);
        status.setTextColor(mutedColor);
        title.setTextColor(textColor);back.setColor(textColor);menu.setColor(textColor);
        search.setColor(textColor);
        avatar.update(path,first(name),chat.getId(),40,online,
                chat.getHasStory(),!chat.getHasUnviewedStory(),panelColor);
        avatar.setContentDescription("Открыть профиль: "+name);
        setContentDescription("Открыть профиль: "+name+(empty(presence)?"":", "+presence));
    }

    private void showMenu(View anchor) {
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(getContext());
        sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(18),dp(10),dp(18),dp(18));
        GradientDrawable surface=new GradientDrawable();
        surface.setColor(Color.luminance(textColor)>.5f?0xF21D2732:0xF2FFFFFF);
        surface.setCornerRadii(new float[]{dp(22),dp(22),dp(22),dp(22),0,0,0,0});
        sheet.setBackground(surface);
        View handle=new View(getContext());
        GradientDrawable handleBg=new GradientDrawable();
        handleBg.setColor(Color.luminance(textColor)>.5f?0x66FFFFFF:0x55000000);handleBg.setCornerRadius(dp(3));
        handle.setBackground(handleBg);
        LayoutParams hp=new LayoutParams(dp(38),dp(5));
        hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(12);
        sheet.addView(handle,hp);

        LinearLayout heading=new LinearLayout(getContext());
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView headingTitle=text(getContext(),"Действия чата",textColor,18,true);
        heading.addView(headingTitle,new LayoutParams(0,dp(44),1f));
        TextView close=text(getContext(),"×",mutedColor,25,false);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть меню чата");
        close.setBackground(SpecialgramUi.ripple(getContext(),Color.luminance(textColor)>.5f?0x22FFFFFF:0x18000000,Color.TRANSPARENT,22f));
        heading.addView(close,new LayoutParams(dp(44),dp(44)));
        sheet.addView(heading);
        close.setOnClickListener(v->dialog.dismiss());

        addMenuAction(sheet,"←","Назад",dialog::dismiss);
        addMenuAction(sheet,"♫̸","Выключить звук",()->{
            dialog.dismiss();showMuteDurationSheet();
        });
        addMenuAction(sheet,"◷","Выключить на время",()->{
            dialog.dismiss();showMuteDurationSheet();
        });
        addMenuAction(sheet,"⌕","Поиск по переписке",()->{
            dialog.dismiss();if(listener!=null)listener.onSearch();
        });
        addMenuAction(sheet,"▤","Очистить историю",()->{
            dialog.dismiss();if(listener!=null)listener.onClearHistory();
        });
        addMenuAction(sheet,animatedMode?"✓":"◷",
                animatedMode?"Отключить постепенную отправку":"Включить постепенную отправку",()->{
            dialog.dismiss();if(listener!=null)listener.onToggleAnimated();
        });

        dialog.setContentView(sheet);dialog.setCancelable(true);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();
            params.dimAmount=.34f;params.width=WindowManager.LayoutParams.MATCH_PARENT;
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.BOTTOM;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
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
        wheel.setWrapSelectorWheel(true);wheel.setVisibleItemCount(5);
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

    private void addMenuAction(LinearLayout parent,String glyph,String title,Runnable action){
        LinearLayout item=new LinearLayout(getContext());
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(8),0,dp(10),0);
        item.setMinimumHeight(dp(54));
        item.setFocusable(true);item.setClickable(true);
        item.setBackground(SpecialgramUi.ripple(getContext(),Color.luminance(textColor)>.5f?0x22FFFFFF:0x18000000,
                Color.luminance(textColor)>.5f?0xFF2B3948:0xFFF0F2F5,12f));
        int iconKind="⌕".equals(glyph)?NativeActionGlyphView.SEARCH
                :"▤".equals(glyph)?NativeActionGlyphView.HISTORY
                :"✓".equals(glyph)?NativeActionGlyphView.CHECK:NativeActionGlyphView.TIMER;
        NativeActionGlyphView icon=new NativeActionGlyphView(getContext(),iconKind,accentColor);
        item.addView(icon,new LayoutParams(dp(42),dp(50)));
        TextView label=text(getContext(),title,textColor,15,false);
        LayoutParams lp=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        lp.leftMargin=dp(10);item.addView(label,lp);
        TextView arrow=text(getContext(),"›",mutedColor,22,false);
        item.addView(arrow,new LayoutParams(dp(26),dp(50)));
        item.setContentDescription(title);
        item.setOnClickListener(v->{if(action!=null)action.run();});
        parent.addView(item,new LayoutParams(LayoutParams.MATCH_PARENT,dp(54)));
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

    private final class SearchGlyph extends View {
        private final Paint searchPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        SearchGlyph(Context context,int color){super(context);this.color=color;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            searchPaint.setColor(color);
            searchPaint.setStyle(Paint.Style.STROKE);
            searchPaint.setStrokeWidth(dp(2));
            searchPaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawCircle(cx-dp(2),cy-dp(2),dp(6.5f),searchPaint);
            canvas.drawLine(cx+dp(3),cy+dp(3),cx+dp(8),cy+dp(8),searchPaint);
            searchPaint.setStyle(Paint.Style.FILL);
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
