package com.dikster.specialgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

/** Native Java settings rows and privacy selectors. */
public final class NativeSettingsRows {
    private NativeSettingsRows() { }

    public static LinearLayout navigation(Context c, String title, String subtitle,
                                          int textColor, int mutedColor, Runnable click) {
        LinearLayout root = vertical(c);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 12), 0, dp(c, 12));
        row.setMinimumHeight(dp(c, 56));
        row.setFocusable(true);row.setClickable(true);
        row.setBackground(SpecialgramUi.ripple(c,0x2233B5E5,Color.TRANSPARENT,10f));
        row.setContentDescription(title+". "+subtitle);
        TextView icon=text(c,navigationGlyph(title),Color.WHITE,21,true);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable iconBackground=new GradientDrawable();
        iconBackground.setColor(navigationColor(title));
        iconBackground.setCornerRadius(dp(c,13));
        icon.setBackground(iconBackground);
        LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(c,44),dp(c,44));
        iconParams.rightMargin=dp(c,14);
        row.addView(icon,iconParams);
        TextView heading = text(c, title, textColor, 15, true);
        TextView detail = text(c, subtitle, mutedColor, 12, false);
        LinearLayout labels = vertical(c);
        labels.addView(heading);
        labels.addView(detail);
        row.addView(labels, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(new ChevronView(c,mutedColor),
                new LinearLayout.LayoutParams(dp(c,16),dp(c,24)));
        row.setOnClickListener(v -> { if (click != null) click.run(); });
        root.addView(row);
        root.addView(divider(c, mutedColor));
        return root;
    }

    private static String navigationGlyph(String title){
        if(title==null)return "•";
        if(title.contains("Внешний вид")||title.contains("Настройки чатов"))return "☷";
        if(title.contains("Уведомления"))return "◖";
        if(title.contains("Конфиденциальность"))return "◆";
        if(title.contains("Данные"))return "◔";
        if(title.contains("Папки"))return "▰";
        if(title.contains("Устройства"))return "▣";
        if(title.contains("Энергосбережение"))return "▱";
        if(title.contains("Язык"))return "◎";
        if(title.contains("Premium"))return "★";
        if(title.contains("Диагностика"))return "⌁";
        if(title.contains("Уникальные"))return "✦";
        if(title.contains("Обложка"))return "▧";
        return "ⓘ";
    }

    private static int navigationColor(String title){
        if(title==null)return 0xFF4388F5;
        if(title.contains("Внешний вид")||title.contains("Настройки чатов"))return 0xFFF29B38;
        if(title.contains("Уведомления"))return 0xFFE6534B;
        if(title.contains("Конфиденциальность"))return 0xFF2DBB70;
        if(title.contains("Данные"))return 0xFF3984E8;
        if(title.contains("Папки"))return 0xFF27A8D8;
        if(title.contains("Устройства"))return 0xFF27A8D8;
        if(title.contains("Энергосбережение"))return 0xFFE99A32;
        if(title.contains("Язык"))return 0xFF9561D9;
        if(title.contains("Premium"))return 0xFF8A65D8;
        if(title.contains("Диагностика"))return 0xFF36A5B9;
        if(title.contains("Уникальные"))return 0xFF8A65D8;
        if(title.contains("Обложка"))return 0xFF3984E8;
        return 0xFF4388F5;
    }

    public static LinearLayout coverChoice(Context c, String title, String subtitle,
                                           boolean selected, int textColor, int mutedColor,
                                           Runnable click) {
        LinearLayout root = vertical(c);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 12), 0, dp(c, 12));
        row.setMinimumHeight(dp(c, 56));
        row.setFocusable(true);row.setClickable(true);
        row.setBackground(SpecialgramUi.ripple(c,0x2233B5E5,Color.TRANSPARENT,10f));
        row.setContentDescription(title+". "+subtitle);
        LinearLayout labels = vertical(c);
        labels.addView(text(c, title, textColor, 16, true));
        labels.addView(text(c, subtitle, mutedColor, 12, false));
        row.addView(labels, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        RadioButton radio = new RadioButton(c);
        radio.setButtonTintList(android.content.res.ColorStateList.valueOf(textColor));
        radio.setChecked(selected);
        row.addView(radio);
        row.setOnClickListener(v -> { if (click != null) click.run(); });
        radio.setOnClickListener(v -> { if (click != null) click.run(); });
        root.addView(row);
        root.addView(divider(c, mutedColor));
        return root;
    }

    public static LinearLayout setting(Context c, String title, String subtitle,
                                       int textColor, int mutedColor) {
        LinearLayout root = vertical(c);
        root.setPadding(0, dp(c, 13), 0, dp(c, 13));
        root.addView(text(c, title, textColor, 15, false));
        TextView detail = text(c, subtitle, mutedColor, 12, false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(c, 3);
        root.addView(detail, params);
        return root;
    }

    public static LinearLayout privacy(Context c,String title,String current,
                                       int textColor,int mutedColor,ChoiceListener listener){
        return privacy(c,title,current,textColor,mutedColor,
                new String[]{"Все","Мои контакты","Никто"},listener);
    }

    public static LinearLayout privacy(Context c,String title,String current,
                                       int textColor,int mutedColor,String[] choices,
                                       ChoiceListener listener){
        LinearLayout root = vertical(c);
        TextView heading = text(c, title, textColor, 16, true);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hp.bottomMargin = dp(c, 5);
        root.addView(heading, hp);
        String[] availableChoices=choices==null?new String[0]:choices.clone();
        for (String choice : availableChoices) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(c, 8), 0, dp(c, 8));
            row.setMinimumHeight(dp(c, 48));
            row.setFocusable(true);row.setClickable(true);
            row.setBackground(SpecialgramUi.ripple(c,0x2233B5E5,Color.TRANSPARENT,8f));
            row.setContentDescription(choice);
            row.addView(text(c, choice, textColor, 14, false),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            RadioButton radio = new RadioButton(c);
            radio.setButtonTintList(android.content.res.ColorStateList.valueOf(textColor));
            radio.setChecked(choice.equals(current));
            row.addView(radio);
            row.setOnClickListener(v -> { if (listener != null) listener.onSelect(choice); });
            radio.setOnClickListener(v -> { if (listener != null) listener.onSelect(choice); });
            root.addView(row);
        }
        root.addView(text(c, "Текущее значение: " + current, mutedColor, 11, false));
        return root;
    }

    public static void updateNavigation(LinearLayout root, Context c, String title,
                                        String subtitle, int textColor, int mutedColor,
                                        Runnable click) {
        replaceContents(root, navigation(c, title, subtitle, textColor, mutedColor, click));
    }

    public static void updateCoverChoice(LinearLayout root, Context c, String title,
                                         String subtitle, boolean selected, int textColor,
                                         int mutedColor, Runnable click) {
        replaceContents(root, coverChoice(c, title, subtitle, selected, textColor, mutedColor, click));
    }

    public static void updateSetting(LinearLayout root, Context c, String title, String subtitle,
                                     int textColor, int mutedColor) {
        replaceContents(root, setting(c, title, subtitle, textColor, mutedColor));
    }

    public static void updatePrivacy(LinearLayout root, Context c, String title, String current,
                                     int textColor, int mutedColor, ChoiceListener listener) {
        replaceContents(root, privacy(c, title, current, textColor, mutedColor, listener));
    }

    private static void replaceContents(LinearLayout target, LinearLayout source) {
        target.removeAllViews();
        while (source.getChildCount() > 0) {
            View child = source.getChildAt(0);
            source.removeViewAt(0);
            target.addView(child);
        }
    }

    public interface ChoiceListener { void onSelect(String value); }

    private static final class ChevronView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        ChevronView(Context context,int color){super(context);this.color=color;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,d=getResources().getDisplayMetrics().density;
            paint.setColor(color);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f*d);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawLine(cx-2*d,cy-5*d,cx+3*d,cy,paint);
            canvas.drawLine(cx+3*d,cy,cx-2*d,cy+5*d,paint);
        }
    }

    private static LinearLayout vertical(Context c) {
        LinearLayout view = new LinearLayout(c);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return view;
    }

    private static TextView text(Context c, String value, int color, int size, boolean bold) {
        TextView view = new TextView(c);
        view.setText(value == null ? "" : value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private static View divider(Context c, int mutedColor) {
        View view = new View(c);
        view.setBackgroundColor((mutedColor & 0x00FFFFFF) | 0x29000000);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return view;
    }

    private static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }
}
