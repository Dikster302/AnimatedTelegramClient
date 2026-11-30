package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Caption step shown after media preparation and before publishing a story. */
public final class NativeStoryCaptionDialog {
    private NativeStoryCaptionDialog() { }

    public static void show(Context context, String title, int panelColor, int textColor,
                            int mutedColor, int accentColor, Runnable onCancel,
                            java.util.function.Consumer<String> onPublish) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(context, 20), dp(context, 18), dp(context, 20), dp(context, 16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(panelColor);
        background.setCornerRadius(dp(context, 20));
        sheet.setBackground(background);

        TextView heading = new TextView(context);
        heading.setText(title == null ? "Подпись к истории" : title);
        heading.setTextColor(textColor);
        heading.setTextSize(19);
        heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        heading.setIncludeFontPadding(false);
        sheet.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(context);
        hint.setText("Добавьте подпись к фото или видео");
        hint.setTextColor(mutedColor);
        hint.setTextSize(13);
        hint.setPadding(0, dp(context, 6), 0, dp(context, 12));
        sheet.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        EditText caption = new EditText(context);
        caption.setTextColor(textColor);
        caption.setHintTextColor(mutedColor);
        caption.setHint("Напишите что-нибудь…");
        caption.setTextSize(15);
        caption.setGravity(Gravity.TOP | Gravity.START);
        caption.setMinLines(2);
        caption.setMaxLines(5);
        caption.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        caption.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        GradientDrawable field = new GradientDrawable();
        field.setColor(0x1FFFFFFF);
        field.setCornerRadius(dp(context, 12));
        field.setStroke(dp(context, 1), 0x557F8B99);
        caption.setBackground(field);
        sheet.addView(caption, new LinearLayout.LayoutParams(-1, dp(context, 112)));

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, dp(context, 48));
        actionsParams.topMargin = dp(context, 12);
        sheet.addView(actions, actionsParams);

        TextView cancel = action(context, "Отмена", mutedColor);
        TextView publish = action(context, "Опубликовать", accentColor);
        actions.addView(cancel, new LinearLayout.LayoutParams(-2, -1));
        actions.addView(publish, new LinearLayout.LayoutParams(-2, -1));
        cancel.setOnClickListener(v -> {
            dialog.dismiss();
            if (onCancel != null) onCancel.run();
        });
        publish.setOnClickListener(v -> {
            String value = caption.getText() == null ? "" : caption.getText().toString().trim();
            dialog.dismiss();
            if (onPublish != null) onPublish.accept(value);
        });

        dialog.setContentView(sheet);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(ignored -> { if (onCancel != null) onCancel.run(); });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            params.dimAmount = .48f;
            window.setAttributes(params);
        }
        dialog.show();
        if (window != null) window.setLayout(
                Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 32),
                        dp(context, 420)), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private static TextView action(Context context, String value, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(14);
        view.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        view.setClickable(true);
        view.setFocusable(true);
        view.setBackground(SpecialgramUi.ripple(context, 0x2233B5E5, Color.TRANSPARENT, dp(context, 10)));
        return view;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
