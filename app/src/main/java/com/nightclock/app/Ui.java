package com.nightclock.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;

/**
 * Material 3 theme entry point and small view helpers shared by the activity, the settings
 * panel and the custom widgets.
 */
public final class Ui {
    // Role aliases used by the settings UI; all are resolved in init().
    public static int ACCENT = 0xFFAAC7FF;
    public static int ACCENT_DARK = 0xFF0A305F;
    public static int TEXT_PRIMARY = 0xFFE2E2E9;
    public static int TEXT_SECONDARY = 0xFFC3C6D0;
    public static int TEXT_TERTIARY = 0xFF8D919B;
    public static int WARN = 0xFFF2B8B5;

    private static boolean inited = false;

    private Ui() {
    }

    /** Resolves the Material 3 colour roles (dynamic colour on Android 12+). Call before building UI. */
    public static void init(Context c) {
        if (inited) return;
        M3.init(c);
        inited = true;
        ACCENT = M3.PRIMARY;
        ACCENT_DARK = M3.ON_PRIMARY;
        TEXT_PRIMARY = M3.ON_SURFACE;
        TEXT_SECONDARY = M3.ON_SURFACE_VARIANT;
        TEXT_TERTIARY = M3.OUTLINE;
        WARN = M3.ERROR;
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Roboto Medium on API 21+, bold on older devices. */
    public static Typeface medium() {
        if (Build.VERSION.SDK_INT >= 21) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        return Typeface.DEFAULT_BOLD;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static GradientDrawable roundRect(Context c, int fill, float radiusDp) {
        return roundRect(c, fill, radiusDp, 0, 0f);
    }

    public static GradientDrawable roundRect(Context c, int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0f) {
            g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        }
        return g;
    }

    /** Rounded background with a Material ripple (API 21+); plain rounded shape on older devices. */
    public static Drawable ripple(Context c, int fill, float radiusDp, int rippleColor) {
        if (Build.VERSION.SDK_INT >= 21) return Api21.ripple(c, fill, radiusDp, rippleColor);
        return roundRect(c, fill, radiusDp);
    }

    /** Outlined rounded background with a ripple. */
    public static Drawable rippleStroke(Context c, int fill, float radiusDp, int strokeColor, float strokeDp, int rippleColor) {
        if (Build.VERSION.SDK_INT >= 21) return Api21.rippleStroke(c, fill, radiusDp, strokeColor, strokeDp, rippleColor);
        return roundRect(c, fill, radiusDp, strokeColor, strokeDp);
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static final class Api21 {
        static Drawable ripple(Context c, int fill, float radiusDp, int rippleColor) {
            GradientDrawable content = roundRect(c, fill, radiusDp);
            GradientDrawable mask = roundRect(c, 0xFFFFFFFF, radiusDp);
            return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
        }

        static Drawable rippleStroke(Context c, int fill, float radiusDp, int strokeColor, float strokeDp, int rippleColor) {
            GradientDrawable content = roundRect(c, fill, radiusDp, strokeColor, strokeDp);
            GradientDrawable mask = roundRect(c, 0xFFFFFFFF, radiusDp);
            return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
        }
    }
}
