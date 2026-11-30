package com.dikster.specialgram;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

/** Full-screen in-app video viewer with native playback controls. */
public final class NativeVideoViewerDialog {
    private NativeVideoViewerDialog() { }

    public static void show(Context context, String path) {
        if (context == null || path == null || path.trim().isEmpty()) return;
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Color.BLACK);
        VideoView video = new VideoView(context);
        root.addView(video, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(context, 12), dp(context, 28), dp(context, 12), dp(context, 8));
        TextView close = new TextView(context);
        close.setText("‹");
        close.setTextColor(Color.WHITE);
        close.setTextSize(34);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть видео");
        close.setBackground(SpecialgramUi.ripple(context, 0x33FFFFFF, Color.TRANSPARENT, 24f));
        top.addView(close, new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        TextView title = new TextView(context);
        title.setText("Видео");
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setGravity(Gravity.CENTER);
        top.addView(title, new LinearLayout.LayoutParams(0, dp(context, 48), 1f));
        root.addView(top, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.black);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.BLACK);
            window.setNavigationBarColor(Color.BLACK);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
        close.setOnClickListener(v -> dialog.dismiss());
        MediaController controls = new MediaController(context);
        controls.setAnchorView(root);
        video.setMediaController(controls);
        video.setOnPreparedListener(player -> {
            player.setScreenOnWhilePlaying(true);
            video.start();
        });
        video.setOnErrorListener((player, what, extra) -> {
            Toast.makeText(context, "Не удалось воспроизвести это видео", Toast.LENGTH_LONG).show();
            return true;
        });
        video.setVideoPath(path);
        dialog.setOnDismissListener(ignored -> {
            try { video.stopPlayback(); } catch (RuntimeException ignoredError) { }
            Window activeWindow = dialog.getWindow();
            if (activeWindow != null)
                activeWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
        dialog.setOnCancelListener(ignored -> {
            try { video.stopPlayback(); } catch (RuntimeException ignoredError) { }
        });
        dialog.show();
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
        com.dikster.specialgram.anim.SpecialgramAnimations.animateDialogIn(root);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
