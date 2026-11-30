package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Non-cancelable progress surface for HEVC story preparation. */
public final class NativeStoryProcessingDialog {
    private NativeStoryProcessingDialog() { }

    public static Dialog show(Context context, int panelColor, int textColor, int mutedColor) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(context, 22), dp(context, 20), dp(context, 22), dp(context, 20));
        GradientDrawable background = new GradientDrawable();
        background.setColor(panelColor);
        background.setCornerRadius(dp(context, 18));
        content.setBackground(background);

        ProgressBar spinner = new ProgressBar(context);
        content.addView(spinner, new LinearLayout.LayoutParams(dp(context, 30), dp(context, 30)));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(0, -2, 1f);
        labelsParams.leftMargin = dp(context, 16);
        content.addView(labels, labelsParams);

        TextView title = new TextView(context);
        title.setText("Подготавливаем видеоисторию");
        title.setTextColor(textColor);
        title.setTextSize(15);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        labels.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Преобразуем в 720×1280 и H.265");
        subtitle.setTextColor(mutedColor);
        subtitle.setTextSize(12);
        subtitle.setPadding(0, dp(context, 4), 0, 0);
        labels.addView(subtitle);

        dialog.setContentView(content);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 40),
                    dp(context, 380));
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            params.dimAmount = .45f;
            window.setAttributes(params);
        }
        dialog.show();
        if (window != null) window.setLayout(
                Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 40),
                        dp(context, 380)), WindowManager.LayoutParams.WRAP_CONTENT);
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(content);
        return dialog;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
