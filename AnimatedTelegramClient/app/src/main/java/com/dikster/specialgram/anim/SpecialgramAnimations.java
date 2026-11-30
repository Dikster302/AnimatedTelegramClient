package com.dikster.specialgram.anim;

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Shared, vsync-driven transitions with temporary hardware layers for smooth native UI motion. */
public final class SpecialgramAnimations {
    private static final long TAB_DURATION_MS = 150L;
    private static final long ITEM_DURATION_MS = 180L;
    private static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(1.5f);

    private SpecialgramAnimations() { }

    /** Subtle active-tab feedback without a large spring or overshoot. */
    public static void animateTabSelection(View view) {
        if (view == null) return;
        view.animate().cancel();
        if (!animationsEnabled()) {
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.animate()
                .scaleX(1.07f)
                .scaleY(1.07f)
                .setDuration(TAB_DURATION_MS / 2)
                .setInterpolator(EASE_OUT)
                .withLayer()
                .withEndAction(() -> view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(TAB_DURATION_MS / 2)
                        .setInterpolator(EASE_OUT)
                        .withLayer()
                        .start())
                .start();
    }

    /** New message appears with a restrained fade and short vertical movement. */
    public static void animateMessageIn(View view) {
        if (view == null) return;
        view.animate().cancel();
        if (!animationsEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setAlpha(0f);
        view.setTranslationY(dp(view, 8f));
        view.setScaleX(0.99f);
        view.setScaleY(0.99f);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(ITEM_DURATION_MS)
                .setInterpolator(EASE_OUT)
                .withLayer()
                .start();
    }

    /** Unread counters use a short scale-in, or appear immediately when motion is disabled. */
    public static void animateCounterIn(View view) {
        if (view == null) return;
        view.animate().cancel();
        view.setVisibility(View.VISIBLE);
        if (!animationsEnabled()) {
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setAlpha(0f);
        view.setScaleX(0.88f);
        view.setScaleY(0.88f);
        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(ITEM_DURATION_MS)
                .setInterpolator(EASE_OUT)
                .withLayer()
                .start();
    }

    /** Shared entrance motion for dialogs and bottom sheets. */
    public static void animateDialogIn(View view) {
        if (view == null) return;
        view.animate().cancel();
        if (!animationsEnabled()) {
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            view.setTranslationY(0f);
            return;
        }
        view.setAlpha(0f);
        view.setScaleX(0.965f);
        view.setScaleY(0.965f);
        view.setTranslationY(dp(view, 8f));
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(190L).setInterpolator(EASE_OUT).withLayer().start();
    }

    private static boolean animationsEnabled() {
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    private static float dp(View view, float value) {
        return value * view.getResources().getDisplayMetrics().density;
    }
}
