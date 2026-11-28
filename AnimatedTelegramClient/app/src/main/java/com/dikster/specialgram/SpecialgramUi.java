package com.dikster.specialgram;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

/** Shared interaction primitives for the native Specialgram interface. */
public final class SpecialgramUi {
    private SpecialgramUi() { }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static RippleDrawable ripple(Context context, int rippleColor,
                                        int baseColor, float radiusDp) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(baseColor);
        content.setCornerRadius(dp(context, radiusDp));

        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(context, radiusDp));

        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    /** Keeps compact glyphs visually small while making their hit area accessible. */
    public static void ensureTouchTarget(View view, int minSizeDp) {
        if (view == null) return;
        int size = dp(view.getContext(), minSizeDp);
        view.setMinimumWidth(size);
        view.setMinimumHeight(size);
        view.setClickable(true);
        view.setFocusable(true);
    }
}
