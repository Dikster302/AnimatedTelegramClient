package com.dikster.specialgram;

import android.content.Context;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.PopupMenu;
import android.widget.TextView;
import com.dikster.specialgram.anim.SpecialgramAnimations;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Native Java chat list row with story avatar, unread counter and chat actions. */
public final class NativeChatRowView extends LinearLayout {
    private static final int ACTION_PIN = 1;
    private static final int ACTION_UNREAD = 2;
    private static final int ACTION_MUTE = 3;
    private static final int ACTION_ARCHIVE = 4;

    private final NativeAvatarView avatar;
    private final TextView title;
    private final TextView preview;
    private final TextView time;
    private final TextView premium;
    private final StatusGlyph pin;
    private final StatusGlyph mute;
    private final TextView unread;
    private TgChat chat;
    private Runnable openAction;
    private Runnable archiveAction;
    private Runnable pinAction;
    private Runnable unreadAction;
    private Runnable muteAction;
    private Runnable previewAction;
    private int textColor;
    private int mutedColor;
    private int accentColor;
    private boolean previousUnreadIndicator;
    private boolean pinned;

    public NativeChatRowView(Context context, TgChat chat, boolean compact,
                             int textColor, int mutedColor, int accentColor, int panelColor,
                             Runnable onOpen, Runnable onArchive, Runnable onPin,
                             Runnable onUnread, Runnable onMute,Runnable onPreview) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(28), dp(compact ? 5 : 8), dp(16), dp(compact ? 5 : 8));
        setMinimumHeight(dp(compact?62:76));
        setBackground(SpecialgramUi.ripple(context, 0x2233B5E5, Color.TRANSPARENT, 0f));
        setClickable(true);
        setFocusable(true);
        setContentDescription("Открыть чат. Удерживайте для дополнительных действий");
        avatar = new NativeAvatarView(context, "", "", 0L, 52, false, false, false, panelColor);
        LayoutParams avatarParams = new LayoutParams(dp(52), dp(52));
        addView(avatar, avatarParams);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        LayoutParams contentParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        contentParams.leftMargin = dp(12);
        addView(content, contentParams);

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        title = new TextView(context);
        title.setTextSize(16);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setSingleLine(true);
        title.setIncludeFontPadding(false);
        title.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        premium = smallLabel(context, 13);
        top.addView(premium);
        pin = new StatusGlyph(context,true);
        LayoutParams pinParams = new LayoutParams(dp(14),dp(14));
        pinParams.leftMargin = dp(4);
        top.addView(pin,pinParams);
        mute = new StatusGlyph(context,false);
        LayoutParams muteParams = new LayoutParams(dp(14),dp(14));
        muteParams.leftMargin = dp(3);
        top.addView(mute,muteParams);

        time = smallLabel(context, 12);
        time.setIncludeFontPadding(false);
        LayoutParams timeParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        timeParams.leftMargin = dp(5);
        top.addView(time, timeParams);

        LinearLayout bottom = new LinearLayout(context);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams bottomParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        bottomParams.topMargin = dp(4);
        content.addView(bottom, bottomParams);

        preview = new TextView(context);
        preview.setTextSize(14);
        preview.setSingleLine(true);
        preview.setIncludeFontPadding(false);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(preview, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        unread = new TextView(context);
        unread.setTextColor(Color.WHITE);
        unread.setTextSize(11);
        unread.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        unread.setGravity(Gravity.CENTER);
        unread.setPadding(dp(6), 0, dp(6), 0);
        GradientDrawable badge = new GradientDrawable();
        badge.setColor(Color.rgb(42, 171, 238));
        badge.setCornerRadius(dp(20));
        unread.setBackground(badge);
        LayoutParams unreadParams = new LayoutParams(LayoutParams.WRAP_CONTENT, dp(21));
        unreadParams.leftMargin = dp(8);
        bottom.addView(unread, unreadParams);

        setOnClickListener(view -> { if (openAction != null) openAction.run(); });
        setOnLongClickListener(view -> { showMenu(); return true; });
        update(chat, compact, textColor, mutedColor, accentColor, panelColor,
                onOpen, onArchive, onPin, onUnread, onMute,onPreview, chat != null && chat.isPinned());
    }

    public void update(TgChat value, boolean compact, int textColor, int mutedColor,
                       int accentColor, int panelColor, Runnable onOpen, Runnable onArchive,
                       Runnable onPin, Runnable onUnread, Runnable onMute,Runnable onPreview,
                       boolean pinnedOverride) {
        this.chat = value;
        this.pinned = pinnedOverride;
        this.textColor = textColor;
        this.mutedColor = mutedColor;
        this.accentColor = accentColor;
        this.openAction = onOpen;
        this.archiveAction = onArchive;
        this.pinAction = onPin;
        this.unreadAction = onUnread;
        this.muteAction = onMute;
        this.previewAction=onPreview;
        setPadding(dp(28), dp(compact ? 5 : 8), dp(16), dp(compact ? 5 : 8));
        setMinimumHeight(dp(compact?62:76));
        avatar.update(value.getAvatarPath(), initials(value.getTitle()), value.getId(), 52,
                value.isOnline(), value.getHasStory(), !value.getHasUnviewedStory(), panelColor);
        avatar.setOnLongClickListener(v->{
            if(previewAction!=null){previewAction.run();return true;}
            return false;
        });
        title.setText(value.getTitle());
        setContentDescription("Чат: " + value.getTitle()
                + (value.getUnreadCount() > 0 ? ", непрочитанных: " + value.getUnreadCount() : "")
                + ". Удерживайте для дополнительных действий");
        title.setTextColor(textColor);
        boolean activity = value.getStatus().startsWith("печатает")
                || value.getStatus().startsWith("записывает")
                || value.getStatus().startsWith("отправляет")
                || value.getStatus().startsWith("выбирает");
        String previewText = activity ? value.getStatus() : value.getPreview().isEmpty()
                ? (value.getStatus().isEmpty() ? "Нет сообщений" : value.getStatus())
                : value.getPreview();
        preview.setText(previewText);
        boolean mediaPreview = previewText.startsWith("📷")
                || previewText.startsWith("🎥");
        preview.setTextColor(activity || mediaPreview ? accentColor : mutedColor);
        preview.setTypeface(Typeface.create(activity ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        premium.setText(value.isPremium() ? "✦" : "");
        premium.setTextColor(Color.rgb(181, 140, 255));
        pin.setVisibility(pinnedOverride?VISIBLE:GONE);
        pin.setColor(mutedColor);
        mute.setVisibility(value.isMuted()?VISIBLE:GONE);
        mute.setColor(mutedColor);
        String timestamp = formatTime(value.getLastDate());
        time.setText(timestamp);
        time.setTextColor(value.getUnreadCount() > 0 || value.isMarkedAsUnread()
                ? accentColor : mutedColor);
        boolean hasUnreadIndicator = value.getUnreadCount() > 0 || value.isMarkedAsUnread();
        if (hasUnreadIndicator) {
            boolean appeared = !previousUnreadIndicator;
            unread.setVisibility(VISIBLE);
            boolean hasCount=value.getUnreadCount()>0;
            unread.setText(hasCount
                    ? (value.getUnreadCount() > 99 ? "99+" : String.valueOf(value.getUnreadCount()))
                    : "");
            unread.setContentDescription(hasCount
                    ? "Непрочитанных сообщений: " + value.getUnreadCount()
                    : "Чат отмечен как непрочитанный");
            GradientDrawable badge = new GradientDrawable();
            badge.setColor(value.isMuted()?mutedColor:accentColor);
            LayoutParams unreadLayout;
            if(hasCount){
                badge.setShape(GradientDrawable.RECTANGLE);
                badge.setCornerRadius(dp(20));
                unread.setPadding(dp(6),0,dp(6),0);
                unreadLayout=new LayoutParams(LayoutParams.WRAP_CONTENT,dp(21));
            }else{
                badge.setShape(GradientDrawable.OVAL);
                unread.setPadding(0,0,0,0);
                unreadLayout=new LayoutParams(dp(8),dp(8));
            }
            unreadLayout.leftMargin=dp(8);
            unread.setLayoutParams(unreadLayout);
            unread.setBackground(badge);
            if (appeared) SpecialgramAnimations.animateCounterIn(unread);
        } else {
            unread.setVisibility(GONE);
        }
        previousUnreadIndicator = hasUnreadIndicator;
    }

    private void showMenu() {
        if (chat == null) return;
        Dialog dialog = new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(getContext());
        sheet.setOrientation(VERTICAL);
        sheet.setPadding(dp(18), dp(10), dp(18), dp(18));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(Color.luminance(textColor)>.5f?0xF21D2732:0xF2FFFFFF);
        surface.setCornerRadii(new float[]{dp(28),dp(28),dp(28),dp(28),0,0,0,0});
        sheet.setBackground(surface);

        View handle = new View(getContext());
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setColor(Color.luminance(textColor)>.5f?0x66FFFFFF:0x55000000);
        handleBg.setCornerRadius(dp(3));
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(38), dp(5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(12);
        sheet.addView(handle, hp);

        LinearLayout heading = new LinearLayout(getContext());
        heading.setGravity(Gravity.CENTER_VERTICAL);
        NativeAvatarView menuAvatar = new NativeAvatarView(getContext(), chat.getAvatarPath(),
                initials(chat.getTitle()), chat.getId(), 42, chat.isOnline(),
                chat.getHasStory(), !chat.getHasUnviewedStory(),
                Color.luminance(textColor)>.5f?0xFF1D2732:0xFFF0F2F5);
        heading.addView(menuAvatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout labels = new LinearLayout(getContext());
        labels.setOrientation(VERTICAL);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1f);
        labelParams.leftMargin = dp(12);
        heading.addView(labels, labelParams);
        TextView name = new TextView(getContext());
        name.setText(chat.getTitle()); name.setTextColor(textColor);
        name.setTextSize(16); name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        name.setIncludeFontPadding(false);
        name.setSingleLine(true); name.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(name);
        TextView subtitle = new TextView(getContext());
        subtitle.setText(chat.getPreview().isEmpty() ? chat.getStatus() : chat.getPreview());
        subtitle.setTextColor(mutedColor); subtitle.setTextSize(12);
        subtitle.setSingleLine(true); subtitle.setEllipsize(TextUtils.TruncateAt.END);
        subtitle.setIncludeFontPadding(false);
        labels.addView(subtitle);
        sheet.addView(heading);
        View divider = new View(getContext());
        divider.setBackgroundColor(Color.luminance(textColor)>.5f?0x22FFFFFF:0x22000000);
        LinearLayout.LayoutParams dpLine = new LinearLayout.LayoutParams(-1, dp(1));
        dpLine.topMargin = dp(14); dpLine.bottomMargin = dp(8);
        sheet.addView(divider, dpLine);

        addMenuAction(sheet, pinned ? "Открепить чат" : "Закрепить чат",
                chat.isPinned() ? "⌖" : "⌖", () -> { if(pinAction!=null)pinAction.run(); },
                textColor, dialog);
        addMenuAction(sheet, chat.isMarkedAsUnread() ? "Отметить прочитанным" : "Отметить непрочитанным",
                "●", () -> { if(unreadAction!=null)unreadAction.run(); },
                textColor, dialog);
        addMenuAction(sheet, chat.isMuted() ? "Включить уведомления" : "Отключить уведомления",
                chat.isMuted() ? "♫" : "♩", () -> { if(muteAction!=null)muteAction.run(); },
                textColor, dialog);
        addMenuAction(sheet, chat.getArchived() ? "Вернуть из архива" : "В архив",
                "▣", () -> { if(archiveAction!=null)archiveAction.run(); },
                textColor, dialog);

        dialog.setContentView(sheet);
        dialog.setCancelable(true);
        Window window = dialog.getWindow();
        if (window != null) window.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = .32f;
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.BOTTOM;
            window.setAttributes(params);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        SpecialgramAnimations.animateDialogIn(sheet);
    }

    private void addMenuAction(LinearLayout parent, String title, String glyph,
                               Runnable action, int color, Dialog dialog) {
        LinearLayout item = new LinearLayout(getContext());
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(8), 0, dp(10), 0);
        item.setMinimumHeight(dp(50));
        item.setFocusable(true);
        item.setClickable(true);
        boolean light=Color.luminance(color)>.5f;
        item.setBackground(SpecialgramUi.ripple(getContext(),light?0x22FFFFFF:0x18000000,
                light?0xFF2B3948:0xFFF0F2F5,12f));
        TextView icon = new TextView(getContext());
        icon.setText(glyph); icon.setTextColor(color); icon.setTextSize(19);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setGravity(Gravity.CENTER);
        item.addView(icon, new LayoutParams(dp(42), dp(48)));
        TextView label = new TextView(getContext());
        label.setText(title); label.setTextColor(color); label.setTextSize(15);label.setIncludeFontPadding(false);
        label.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        LayoutParams labelParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = dp(8);
        item.addView(label, labelParams);
        item.setContentDescription(title);
        item.setOnClickListener(v -> {
            dialog.dismiss();
            if (action != null) action.run();
        });
        parent.addView(item, new LayoutParams(LayoutParams.MATCH_PARENT, dp(50)));
    }

    private final class StatusGlyph extends View {
        private final Paint glyphPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean pinned;
        private int color=Color.GRAY;
        StatusGlyph(Context context,boolean pinned){super(context);this.pinned=pinned;}
        void setColor(int value){color=value;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            glyphPaint.setColor(color);
            glyphPaint.setStrokeWidth(dp(1.45f));
            glyphPaint.setStrokeCap(Paint.Cap.ROUND);
            glyphPaint.setStrokeJoin(Paint.Join.ROUND);
            if(pinned){
                canvas.save();
                canvas.rotate(38f,cx,cy);
                glyphPaint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(cx-dp(3),cy-dp(6),cx+dp(3),cy+dp(1),
                        dp(2.2f),dp(2.2f),glyphPaint);
                canvas.drawLine(cx,cy+dp(1),cx,cy+dp(7),glyphPaint);
                canvas.drawLine(cx-dp(3),cy+dp(1),cx+dp(3),cy+dp(1),glyphPaint);
                canvas.restore();
            }else{
                glyphPaint.setStyle(Paint.Style.FILL);
                Path speaker=new Path();
                speaker.moveTo(cx-dp(6),cy-dp(2));
                speaker.lineTo(cx-dp(3),cy-dp(2));
                speaker.lineTo(cx+dp(1),cy-dp(5));
                speaker.lineTo(cx+dp(1),cy+dp(5));
                speaker.lineTo(cx-dp(3),cy+dp(2));
                speaker.lineTo(cx-dp(6),cy+dp(2));
                speaker.close();
                canvas.drawPath(speaker,glyphPaint);
                glyphPaint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx+dp(3),cy-dp(3),cx+dp(6),cy+dp(3),glyphPaint);
                canvas.drawLine(cx+dp(6),cy-dp(3),cx+dp(3),cy+dp(3),glyphPaint);
            }
            glyphPaint.setStyle(Paint.Style.FILL);
        }
    }

    private TextView smallLabel(Context context, int size) {
        TextView view = new TextView(context);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private String initials(String value) {
        if (value == null || value.trim().isEmpty()) return "T";
        String[] words = value.trim().split("\\s+");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < words.length && i < 2; i++)
            if (!words[i].isEmpty()) result.append(words[i].substring(0, 1).toUpperCase(Locale.getDefault()));
        return result.length() == 0 ? "T" : result.toString();
    }

    private String formatTime(int timestamp) {
        if (timestamp <= 0) return "";
        try {
            Date date = new Date(timestamp * 1000L);
            Calendar today = Calendar.getInstance();
            Calendar messageDay = Calendar.getInstance();
            messageDay.setTime(date);
            Calendar yesterday = (Calendar) today.clone();
            yesterday.add(Calendar.DAY_OF_YEAR, -1);
            boolean isToday=today.get(Calendar.YEAR)==messageDay.get(Calendar.YEAR)
                    &&today.get(Calendar.DAY_OF_YEAR)==messageDay.get(Calendar.DAY_OF_YEAR);
            boolean isYesterday = yesterday.get(Calendar.YEAR) == messageDay.get(Calendar.YEAR)
                    && yesterday.get(Calendar.DAY_OF_YEAR) == messageDay.get(Calendar.DAY_OF_YEAR);
            if(isToday)return new SimpleDateFormat("HH:mm",Locale.getDefault()).format(date);
            if(isYesterday)return "Вчера";
            Calendar weekStart=(Calendar)today.clone();
            weekStart.set(Calendar.DAY_OF_WEEK,weekStart.getFirstDayOfWeek());
            weekStart.set(Calendar.HOUR_OF_DAY,0);weekStart.set(Calendar.MINUTE,0);
            weekStart.set(Calendar.SECOND,0);weekStart.set(Calendar.MILLISECOND,0);
            if(!messageDay.before(weekStart))
                return new SimpleDateFormat("EEE",Locale.getDefault()).format(date);
            Calendar messageYear=(Calendar)messageDay.clone();
            return today.get(Calendar.YEAR)==messageYear.get(Calendar.YEAR)
                    ?new SimpleDateFormat("dd.MM",Locale.getDefault()).format(date)
                    :new SimpleDateFormat("dd.MM.yy",Locale.getDefault()).format(date);
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
