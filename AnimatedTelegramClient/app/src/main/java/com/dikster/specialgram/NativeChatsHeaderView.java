package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.widget.LinearLayout;

import android.widget.TextView;

/** Compact Specialgram title bar following Telegram's familiar Android layout. */
public final class NativeChatsHeaderView extends LinearLayout {
    public interface Listener {
        void onSelectTab(int tab);
        void onSort(boolean newestFirst);
        void onToggleUnread();
        void onSearch();
        void onToggleTheme();
        void onOpenCalls();
        void onCreateGroup();
        void onSavedMessages();
        void onOpenArchive();
    }

    private final TextView title;
    private final TextView subtitle;
    private final MenuButton menuButton;
    private final SearchButton searchButton;
    private Listener listener;
    private String themeName="Telegram";
    private int selectedTab;
    private int textColor=Color.WHITE;
    private String titleEmoji="";

    public NativeChatsHeaderView(Context context,int tab,int count,boolean unread,
            boolean newest,int textColor,TgAccount account,String themeName,Listener listener) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(8),dp(3),dp(8),dp(3));
        this.themeName=themeName==null?"Telegram":themeName;
        titleEmoji=context.getSharedPreferences("appearance",Context.MODE_PRIVATE).getString("chatTitleEmoji","");

        menuButton=new MenuButton(context,textColor);
        menuButton.setContentDescription("Открыть меню Specialgram");
        menuButton.setBackground(ripple());
        menuButton.setOnClickListener(this::showMenu);
        BrandLogoView brandLogo=new BrandLogoView(context);
        addView(brandLogo,new LayoutParams(dp(42),dp(42)));

        LinearLayout brandText=new LinearLayout(context);
        brandText.setOrientation(VERTICAL);
        brandText.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams brandParams=new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f);
        brandParams.leftMargin=dp(8);
        title=text(context,"Specialgram",textColor,20,false);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        title.setContentDescription("Specialgram");
        title.setGravity(Gravity.CENTER_VERTICAL);
        brandText.addView(title,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        subtitle=text(context,"Быстрее. Красивее. Удобнее.",0xFFD8D5F5,11,false);
        subtitle.setSingleLine(true);
        subtitle.setAlpha(.94f);
        LayoutParams subtitleParams=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin=dp(3);
        brandText.addView(subtitle,subtitleParams);
        addView(brandText,brandParams);

        searchButton=new SearchButton(context,textColor);
        searchButton.setContentDescription("Поиск по чатам и сообщениям");
        searchButton.setMinimumWidth(dp(48));
        searchButton.setMinimumHeight(dp(48));
        searchButton.setBackground(ripple());
        searchButton.setOnClickListener(v -> {
            if (this.listener != null) this.listener.onSearch();
        });
        addView(searchButton,new LayoutParams(dp(48),dp(48)));
        addView(menuButton,new LayoutParams(dp(48),dp(48)));

        update(tab,count,unread,newest,textColor,account,this.themeName,listener);
    }

    public void update(int tab,int count,boolean unread,boolean newest,int textColor,
            TgAccount account,String theme,Listener callback) {
        selectedTab=tab;
        this.textColor=textColor;
        themeName=theme==null?"Telegram":theme;
        listener=callback;
        titleEmoji=getContext().getSharedPreferences("appearance",Context.MODE_PRIVATE).getString("chatTitleEmoji","");
        title.setText(tab==0?(titleEmoji.isEmpty()?"Specialgram":titleEmoji+" Specialgram"):tab==1?"Контакты":tab==2?"Настройки":tab==3?"Профиль":"Звонки");
        title.setTextColor(textColor);
        title.setContentDescription(title.getText());
        subtitle.setVisibility(tab==0?VISIBLE:GONE);
        subtitle.setTextColor(Color.luminance(textColor)>.5f?0xFF596574:0xFFD8D5F5);
        menuButton.setColor(textColor);
        menuButton.setVisibility(tab==0?VISIBLE:GONE);
        searchButton.setColor(textColor);
        searchButton.setVisibility(tab==0?VISIBLE:GONE);
    }

    private void showMenu(View anchor) {
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(getContext());
        sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(18),dp(10),dp(18),dp(18));
        GradientDrawable surface=new GradientDrawable();
        surface.setColor(sheetSurface());
        surface.setCornerRadii(new float[]{dp(22),dp(22),dp(22),dp(22),0,0,0,0});
        sheet.setBackground(surface);
        View handle=new View(getContext());
        GradientDrawable handleBg=new GradientDrawable();handleBg.setColor(sheetHandle());handleBg.setCornerRadius(dp(3));
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(38),dp(5));
        hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(12);sheet.addView(handle,hp);
        LinearLayout heading=new LinearLayout(getContext());heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView headingTitle=text(getContext(),"Дополнительно",textColor,18,true);
        heading.addView(headingTitle,new LayoutParams(0,dp(44),1f));
        TextView close=text(getContext(),"×",sheetMuted(),25,false);close.setGravity(Gravity.CENTER);
        close.setBackground(ripple());close.setContentDescription("Закрыть меню");
        heading.addView(close,new LayoutParams(dp(44),dp(44)));sheet.addView(heading);
        close.setOnClickListener(v->dialog.dismiss());
        boolean darkTheme=themeName.equalsIgnoreCase("Midnight")||themeName.equalsIgnoreCase("Чёрная");
        addMenuItem(sheet,darkTheme?NativeActionGlyphView.SUN:NativeActionGlyphView.MOON,
                darkTheme?"Дневной режим":"Ночной режим",()->{
            dialog.dismiss();if(listener!=null)listener.onToggleTheme();
        },false);
        addMenuItem(sheet,NativeActionGlyphView.PERSON,"Контакты",()->{
            dialog.dismiss();if(listener!=null)listener.onSelectTab(1);
        },false);
        addMenuItem(sheet,NativeActionGlyphView.SETTINGS,"Настройки",()->{
            dialog.dismiss();if(listener!=null)listener.onSelectTab(2);
        },false);
        addMenuItem(sheet,NativeActionGlyphView.GROUP,"Создать группу",()->{
            dialog.dismiss();if(listener!=null)listener.onCreateGroup();
        },false);
        addMenuItem(sheet,NativeActionGlyphView.ARCHIVE,"Архив",()->{
            dialog.dismiss();if(listener!=null)listener.onOpenArchive();
        },false);
        addMenuItem(sheet,NativeActionGlyphView.STAR,"Избранное",()->{
            dialog.dismiss();if(listener!=null)listener.onSavedMessages();
        },false);
        addMenuItem(sheet,NativeActionGlyphView.SPARKLE,"Эмодзи заголовка",()->{
            dialog.dismiss();chooseEmoji();
        },false);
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

    private void addMenuItem(LinearLayout parent,int iconKind,String label,Runnable action,boolean disabled){
        LinearLayout item=new LinearLayout(getContext());
        item.setOrientation(HORIZONTAL);item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(8),0,dp(10),0);
        item.setMinimumHeight(dp(50));item.setEnabled(!disabled);
        item.setFocusable(!disabled);item.setClickable(!disabled);
        GradientDrawable itemGlass=new GradientDrawable();
        itemGlass.setColor(sheetAlt());itemGlass.setCornerRadius(dp(14));
        itemGlass.setStroke(dp(1),0x22FFFFFF);
        item.setBackground(SpecialgramUi.ripple(getContext(),0x22FFFFFF,sheetAlt(),14f));
        NativeActionGlyphView icon=new NativeActionGlyphView(getContext(),iconKind,
                disabled?sheetMuted():textColor);
        item.addView(icon,new LayoutParams(dp(42),dp(48)));
        TextView title=text(getContext(),label,disabled?sheetMuted():textColor,15,true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        item.addView(title,new LayoutParams(0,LayoutParams.MATCH_PARENT,1f));
        item.setContentDescription(label);
        if(!disabled)item.setOnClickListener(v->{if(action!=null)action.run();});
        LayoutParams itemParams=new LayoutParams(LayoutParams.MATCH_PARENT,dp(50));
        itemParams.setMargins(0,dp(3),0,dp(3));
        parent.addView(item,itemParams);
    }

    private void chooseEmoji() {
        String[] emojis={"⭐","✨","🔥","💎","🚀","🌙","❤️","🦋","⚡","☀️","🎯","👑"};
        Dialog dialog=new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(getContext());sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(18),dp(14),dp(18),dp(18));
        GradientDrawable bg=new GradientDrawable();bg.setColor(sheetSurface());bg.setCornerRadius(dp(22));
        sheet.setBackground(bg);
        LinearLayout header=new LinearLayout(getContext());header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(text(getContext(),"Эмодзи Specialgram",textColor,18,true),
                new LayoutParams(0,dp(46),1f));
        TextView close=text(getContext(),"×",sheetMuted(),25,false);close.setGravity(Gravity.CENTER);
        close.setBackground(ripple());header.addView(close,new LayoutParams(dp(44),dp(44)));
        close.setOnClickListener(v->dialog.dismiss());sheet.addView(header);
        for(int row=0;row<3;row++){
            LinearLayout line=new LinearLayout(getContext());line.setGravity(Gravity.CENTER);
            for(int col=0;col<4;col++){
                String emoji=emojis[row*4+col];
                TextView choice=text(getContext(),emoji,textColor,27,false);
                choice.setGravity(Gravity.CENTER);choice.setBackground(SpecialgramUi.ripple(
                        getContext(),0x22FFFFFF,sheetAlt(),14f));
                choice.setContentDescription("Выбрать эмодзи "+emoji);
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(56),1f);
                cp.setMargins(dp(3),dp(3),dp(3),dp(3));line.addView(choice,cp);
                choice.setOnClickListener(v->{
                    getContext().getSharedPreferences("appearance",Context.MODE_PRIVATE)
                            .edit().putString("chatTitleEmoji",emoji).apply();
                    titleEmoji=emoji;
                    if(selectedTab==0){title.setText(titleEmoji+" Specialgram");title.setContentDescription(title.getText());}
                    dialog.dismiss();
                });
            }
            sheet.addView(line,new LayoutParams(LayoutParams.MATCH_PARENT,dp(62)));
        }
        dialog.setContentView(sheet);
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if(window!=null){
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.38f;
            params.width=Math.min(dp(360),getResources().getDisplayMetrics().widthPixels-dp(32));
            params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.CENTER;
            window.setAttributes(params);window.setLayout(params.width,params.height);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(sheet);
    }

    private RippleDrawable ripple() {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x2233B5E5), null, mask);
    }

    private int sheetSurface(){return Color.luminance(textColor)>.5f?0xD91D2732:0xD9FFFFFF;}
    private int sheetAlt(){return Color.luminance(textColor)>.5f?0xB82B3948:0xB8E8EDF2;}
    private int sheetMuted(){return Color.luminance(textColor)>.5f?0xFFB8C4CE:0xFF687786;}
    private int sheetHandle(){return Color.luminance(textColor)>.5f?0x66FFFFFF:0x55000000;}

    private TextView text(Context context,String value,int color,int size,boolean bold) {
        TextView view=new TextView(context);view.setText(value);view.setTextColor(color);
        view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        view.setBackground(ripple());
        return view;
    }

    private final class BrandLogoView extends View {
        private final Paint logoPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        BrandLogoView(Context context){super(context);setContentDescription("Логотип Specialgram");}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.46f;
            logoPaint.setShader(new android.graphics.RadialGradient(cx-r*.15f,cy-r*.28f,r*1.35f,
                    new int[]{0xFF5146A9,0xFF171A3B,0xFF080D1C},null,android.graphics.Shader.TileMode.CLAMP));
            canvas.drawCircle(cx,cy,r,logoPaint);logoPaint.setShader(null);
            logoPaint.setStyle(Paint.Style.STROKE);logoPaint.setStrokeWidth(dp(1.4f));
            logoPaint.setColor(0xFFB7A7FF);canvas.drawCircle(cx,cy,r-dp(1),logoPaint);
            logoPaint.setStyle(Paint.Style.FILL);logoPaint.setColor(Color.WHITE);
            android.graphics.Path plane=new android.graphics.Path();
            plane.moveTo(cx-r*.55f,cy-r*.04f);plane.lineTo(cx+r*.58f,cy-r*.48f);
            plane.quadTo(cx+r*.73f,cy-r*.55f,cx+r*.62f,cy-r*.34f);
            plane.lineTo(cx+r*.28f,cy+r*.48f);plane.quadTo(cx+r*.24f,cy+r*.56f,cx+r*.16f,cy+r*.48f);
            plane.lineTo(cx-r*.02f,cy+r*.19f);plane.lineTo(cx-r*.26f,cy+r*.34f);
            plane.quadTo(cx-r*.34f,cy+r*.37f,cx-r*.32f,cy+r*.27f);
            plane.lineTo(cx-r*.25f,cy+r*.06f);plane.close();canvas.drawPath(plane,logoPaint);
        }
    }

    private final class MenuButton extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        MenuButton(Context context,int color){
            super(context);this.color=color;setClickable(true);setFocusable(true);
        }
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            paint.setColor(color);paint.setStyle(Paint.Style.FILL);
            for(int i=-1;i<=1;i++)canvas.drawCircle(cx,cy+i*dp(6),dp(1.8f),paint);
        }
    }

    private final class SearchButton extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        SearchButton(Context context,int color){
            super(context);this.color=color;setClickable(true);setFocusable(true);
        }
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            paint.setColor(color);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawCircle(cx-dp(2),cy-dp(2),dp(7),paint);
            canvas.drawLine(cx+dp(3),cy+dp(3),cx+dp(9),cy+dp(9),paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
