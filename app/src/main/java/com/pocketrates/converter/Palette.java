package com.pocketrates.converter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.Button;

final class Palette {
    static final int CANVAS = 0xff101512;
    static final int SURFACE = 0xff1a231d;
    static final int BORDER = 0xff34463a;
    static final int TEXT = 0xfff5f6eb;
    static final int SECONDARY = 0xffb6c5b9;
    static final int ACCENT = 0xffc3f684;
    static final int PAPER = 0xffedf3d9;
    static final int DARK_INK = 0xff1e3024;
    static final int DARK_MUTED = 0xff465b4c;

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
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x245f9470),
                surface(context, background, 16, border), null));
    }

    private Palette() {}
}
