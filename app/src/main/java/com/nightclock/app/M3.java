package com.nightclock.app;

import android.content.Context;
import android.os.Build;

/**
 * Material 3 (Material You) dark colour roles.
 * Android 12+ takes the palette from the system wallpaper colours (dynamic colour); older
 * devices fall back to the baseline blue M3 dark scheme.
 */
public final class M3 {
    public static int PRIMARY, ON_PRIMARY, PRIMARY_CONTAINER, ON_PRIMARY_CONTAINER;
    public static int SECONDARY_CONTAINER, ON_SECONDARY_CONTAINER;
    public static int SURFACE, SURFACE_CONTAINER, SURFACE_HIGH, SURFACE_HIGHEST;
    public static int ON_SURFACE, ON_SURFACE_VARIANT, OUTLINE, OUTLINE_VARIANT;
    public static int ERROR, ERROR_CONTAINER, ON_ERROR_CONTAINER;
    public static boolean DYNAMIC = false;

    private static boolean inited = false;

    private M3() {
    }

    private static final int[] SUFFIX = {0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000};
    private static final String[] PALETTES = {"system_accent1_", "system_accent2_", "system_neutral1_", "system_neutral2_"};
    private static final int P_ACCENT1 = 0, P_ACCENT2 = 1, P_NEUTRAL1 = 2, P_NEUTRAL2 = 3;

    public static synchronized void init(Context c) {
        if (inited) return;
        inited = true;
        boolean dyn = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                dyn = loadDynamic(c.getApplicationContext());
            } catch (Throwable t) {
                dyn = false;
            }
        }
        if (!dyn) loadBaseline();
        DYNAMIC = dyn;
        ERROR = 0xFFF2B8B5;
        ERROR_CONTAINER = 0xFF8C1D18;
        ON_ERROR_CONTAINER = 0xFFF9DEDC;
    }

    /**
     * Reads the system tonal palettes (Android 12+ wallpaper colours). Vendors differ in how the
     * resource suffix maps to a palette tone (AOSP: suffix = tone*10; some ROMs, e.g. MIUI, store the
     * palette in the opposite order), so the palette is ordered by measured luminance and every
     * role simply picks the tone closest to its Material 3 dark-scheme target.
     */
    private static boolean loadDynamic(Context app) throws Exception {
        final int n = SUFFIX.length;
        int[][] pal = new int[4][n];
        for (int p = 0; p < 4; p++) {
            for (int i = 0; i < n; i++) {
                java.lang.reflect.Field f = android.R.color.class.getField(PALETTES[p] + SUFFIX[i]);
                pal[p][i] = app.getColor(f.getInt(null));
            }
        }
        // Which end of the suffix list is the light end?
        boolean inverted = lum(pal[P_ACCENT1][10]) < lum(pal[P_ACCENT1][4]); // accent1_800 vs accent1_200
        int[] tone = new int[n];
        for (int i = 0; i < n; i++) tone[i] = inverted ? 100 - SUFFIX[i] / 10 : SUFFIX[i] / 10;

        PRIMARY = pick(pal[P_ACCENT1], tone, 80);
        ON_PRIMARY = pick(pal[P_ACCENT1], tone, 20);
        PRIMARY_CONTAINER = pick(pal[P_ACCENT1], tone, 30);
        ON_PRIMARY_CONTAINER = pick(pal[P_ACCENT1], tone, 90);
        SECONDARY_CONTAINER = pick(pal[P_ACCENT2], tone, 30);
        ON_SECONDARY_CONTAINER = pick(pal[P_ACCENT2], tone, 90);
        SURFACE = pick(pal[P_NEUTRAL1], tone, 4);
        SURFACE_CONTAINER = pick(pal[P_NEUTRAL1], tone, 12);
        SURFACE_HIGH = pick(pal[P_NEUTRAL1], tone, 18);
        SURFACE_HIGHEST = pick(pal[P_NEUTRAL1], tone, 26);
        ON_SURFACE = pick(pal[P_NEUTRAL1], tone, 90);
        ON_SURFACE_VARIANT = pick(pal[P_NEUTRAL2], tone, 80);
        OUTLINE = pick(pal[P_NEUTRAL2], tone, 60);
        OUTLINE_VARIANT = pick(pal[P_NEUTRAL2], tone, 30);

        // Sanity check: a dark scheme needs a light primary and light text on a dark surface.
        if (lum(PRIMARY) < lum(SURFACE) + 90 || lum(ON_SURFACE) < lum(SURFACE) + 90 || lum(PRIMARY) > 235) {
            return false;
        }
        return true;
    }

    private static int pick(int[] palette, int[] tone, int target) {
        int best = 0, bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < palette.length; i++) {
            int diff = Math.abs(tone[i] - target);
            if (diff < bestDiff || (diff == bestDiff && tone[i] < tone[best])) {
                bestDiff = diff;
                best = i;
            }
        }
        return palette[best] | 0xFF000000;
    }

    private static int lum(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }

    private static void loadBaseline() {
        // Baseline Material 3 dark scheme (blue seed) for Android 11 and older.
        PRIMARY = 0xFFAAC7FF;
        ON_PRIMARY = 0xFF0A305F;
        PRIMARY_CONTAINER = 0xFF284777;
        ON_PRIMARY_CONTAINER = 0xFFD6E3FF;
        SECONDARY_CONTAINER = 0xFF3E4759;
        ON_SECONDARY_CONTAINER = 0xFFDAE2F9;
        SURFACE = 0xFF111318;
        SURFACE_CONTAINER = 0xFF1B1E24;
        SURFACE_HIGH = 0xFF262A31;
        SURFACE_HIGHEST = 0xFF33373F;
        ON_SURFACE = 0xFFE2E2E9;
        ON_SURFACE_VARIANT = 0xFFC3C6D0;
        OUTLINE = 0xFF8D919B;
        OUTLINE_VARIANT = 0xFF43474F;
    }

    /** Replaces the alpha channel of an opaque colour. */
    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    /** Linear blend between two ARGB colours (t = 0 -> a, t = 1 -> b). */
    public static int blend(int a, int b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        int aa = (a >>> 24) & 0xFF, ba = (b >>> 24) & 0xFF;
        int ar = (a >> 16) & 0xFF, br = (b >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF, bg = (b >> 8) & 0xFF;
        int ab = a & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        int al = Math.round(aa + (ba - aa) * t);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }
}
