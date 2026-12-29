package com.nightclock.app;

/**
 * Pure-Java HLS (hue / lightness / saturation) <-> RGB conversion, so it can be unit-tested on a desktop JVM.
 * Hue is in degrees 0..360, saturation and lightness are in percent 0..100.
 */
public final class Hls {
    private Hls() {
    }

    /** Builds an opaque ARGB colour from HLS values. */
    public static int toColor(float hueDeg, float saturation, float lightness) {
        float hDeg = hueDeg % 360f;
        if (hDeg < 0f) hDeg += 360f;
        float h = hDeg / 360f;
        float s = clamp(saturation, 0f, 100f) / 100f;
        float l = clamp(lightness, 0f, 100f) / 100f;

        float r;
        float g;
        float b;
        if (s == 0f) {
            r = g = b = l;
        } else {
            float q = l < 0.5f ? l * (1f + s) : l + s - l * s;
            float p = 2f * l - q;
            r = hue2rgb(p, q, h + 1f / 3f);
            g = hue2rgb(p, q, h);
            b = hue2rgb(p, q, h - 1f / 3f);
        }
        int ri = Math.round(clamp(r, 0f, 1f) * 255f);
        int gi = Math.round(clamp(g, 0f, 1f) * 255f);
        int bi = Math.round(clamp(b, 0f, 1f) * 255f);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }

    /** Converts an RGB colour to HLS: {hue 0..360, saturation 0..100, lightness 0..100}. */
    public static float[] fromColor(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f;
        float h;
        float s;
        if (max == min) {
            h = 0f;
            s = 0f;
        } else {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) {
                h = (g - b) / d + (g < b ? 6f : 0f);
            } else if (max == g) {
                h = (b - r) / d + 2f;
            } else {
                h = (r - g) / d + 4f;
            }
            h /= 6f;
        }
        return new float[]{h * 360f, s * 100f, l * 100f};
    }

    private static float hue2rgb(float p, float q, float t) {
        float tt = t;
        if (tt < 0f) tt += 1f;
        if (tt > 1f) tt -= 1f;
        if (tt < 1f / 6f) return p + (q - p) * 6f * tt;
        if (tt < 0.5f) return q;
        if (tt < 2f / 3f) return p + (q - p) * (2f / 3f - tt) * 6f;
        return p;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
