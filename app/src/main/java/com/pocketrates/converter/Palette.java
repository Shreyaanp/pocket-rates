package com.pocketrates.converter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.Button;

final class Palette {
    static final int CANVAS = 0xff0b1021;
    static final int SURFACE = 0xdb242e4c;
    static final int BORDER = 0xff536384;
    static final int TEXT = 0xfff5f6ff;
    static final int SECONDARY = 0xffc2cce9;
    static final int ACCENT = 0xffbcd1ff;
    static final int PAPER = 0xe7dae5ff;
    static final int DARK_INK = 0xff142448;
    static final int DARK_MUTED = 0xff344768;

    static int dp(Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable surface(Context context, int color, int radius, int border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radius));
        if (border != 0) drawable.setStroke(dp(context, 1), border);
        return drawable;
    }

    static void styleButton(Button button, int background, int foreground, int border) {
        Context context = button.getContext();
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setTextColor(foreground);
        button.setTextSize(14);
        button.setLetterSpacing(0);
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x328da8ec),
                surface(context, background, 16, border), null));
    }

    private Palette() {}
}
