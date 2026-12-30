package com.nightclock.app;

import android.content.Context;
import android.graphics.Path;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * G3-continuous outlines for the reference-digit clock styles (BUTANO / GOODGIRL / SERIF).
 *
 * The outlines are generated from ref/ref_digits_*.png by tools/make_digit_paths.py: every smooth arc
 * is a quintic (degree-5) B-spline with simple knots (C4, hence G3-continuous: tangent, curvature
 * and curvature slope all match at every joint) and is stored span by span as an exact quintic
 * Bezier. Text assets in assets/digits/&lt;name&gt;.txt: one line with the digit (0-9) followed by one
 * line of path commands (M / L / C / Q / Z). Coordinates are in design units where the nominal digit
 * ink height is 1000 units, y points down, x = 0 is the cell centre line and y = 0 the nominal ink
 * top (round digits may overshoot a few units above or below).
 *
 * android.graphics.Path only knows cubic curves, so every quintic span is split into
 * QUINTIC_PIECES cubic Hermite pieces (positions + derivatives of the quintic at the piece ends;
 * the deviation from the exact quintic stays below 0.002 design units, i.e. under 0.002 px for a
 * 1000 px tall digit). Sharp corners of the type design (SERIF) are G0 joints between consecutive
 * spans.
 */
final class GlyphPaths {
    static final float UNITS = 1000f;
    private static final int QUINTIC_PIECES = 10;

    final Path[] digits = new Path[10];

    private GlyphPaths() { }

    /** Loads assets/digits/&lt;name&gt;.txt; returns null when the asset is missing or malformed. */
    static GlyphPaths load(Context ctx, String name) {
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open("digits/" + name + ".txt"), "UTF-8"));
            GlyphPaths gp = new GlyphPaths();
            String line;
            int pending = -1;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.length() == 0 || line.charAt(0) == '#') continue;
                if (pending < 0) {
                    pending = line.charAt(0) - '0';
                    if (pending < 0 || pending > 9) return null;
                } else {
                    gp.digits[pending] = parsePath(line);
                    pending = -1;
                }
            }
            if (pending >= 0) return null;
            for (int i = 0; i < 10; i++) {
                if (gp.digits[i] == null) return null;
            }
            return gp;
        } catch (Exception e) {
            return null;
        } finally {
            if (br != null) try { br.close(); } catch (IOException ignored) { }
        }
    }

    private static Path parsePath(String data) {
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        String[] t = data.split(" ");
        int i = 0;
        float cx = 0f, cy = 0f;      // current point
        while (i < t.length) {
            String c = t[i++];
            if (c.equals("M")) {
                cx = f(t[i++]);
                cy = f(t[i++]);
                p.moveTo(cx, cy);
            } else if (c.equals("L")) {
                cx = f(t[i++]);
                cy = f(t[i++]);
                p.lineTo(cx, cy);
            } else if (c.equals("C")) {
                float x1 = f(t[i++]), y1 = f(t[i++]);
                float x2 = f(t[i++]), y2 = f(t[i++]);
                cx = f(t[i++]);
                cy = f(t[i++]);
                p.cubicTo(x1, y1, x2, y2, cx, cy);
            } else if (c.equals("Q")) {
                // quintic Bezier: 4 control points + end point
                float x1 = f(t[i++]), y1 = f(t[i++]);
                float x2 = f(t[i++]), y2 = f(t[i++]);
                float x3 = f(t[i++]), y3 = f(t[i++]);
                float x4 = f(t[i++]), y4 = f(t[i++]);
                float x5 = f(t[i++]), y5 = f(t[i++]);
                quinticTo(p, cx, cy, x1, y1, x2, y2, x3, y3, x4, y4, x5, y5);
                cx = x5;
                cy = y5;
            } else if (c.equals("Z")) {
                p.close();
            }
        }
        return p;
    }

    /**
     * Converts one quintic Bezier (P0..P5) into QUINTIC_PIECES cubic Hermite pieces and appends them
     * to {@code p}. Piece k covers t in [k/N, (k+1)/N] with the exact end points and end derivatives
     * of the quintic, so the pieces reproduce the C4 spline to well below 0.002 design units.
     */
    private static void quinticTo(Path p, float x0, float y0, float x1, float y1,
                                  float x2, float y2, float x3, float y3, float x4, float y4,
                                  float x5, float y5) {
        final int n = QUINTIC_PIECES;
        final float h = 1f / n;
        float prevX = x0, prevY = y0, prevDx = 0f, prevDy = 0f;
        for (int k = 0; k <= n; k++) {
            float t = k * h;
            float mt = 1f - t;
            // Bernstein weights of the quintic and of its derivative (quartic on the 5 differences)
            float b0 = mt * mt * mt * mt * mt;
            float b1 = 5f * mt * mt * mt * mt * t;
            float b2 = 10f * mt * mt * mt * t * t;
            float b3 = 10f * mt * mt * t * t * t;
            float b4 = 5f * mt * t * t * t * t;
            float b5 = t * t * t * t * t;
            float px = b0 * x0 + b1 * x1 + b2 * x2 + b3 * x3 + b4 * x4 + b5 * x5;
            float py = b0 * y0 + b1 * y1 + b2 * y2 + b3 * y3 + b4 * y4 + b5 * y5;
            float d0 = 5f * mt * mt * mt * mt;
            float d1 = 20f * mt * mt * mt * t;
            float d2 = 30f * mt * mt * t * t;
            float d3 = 20f * mt * t * t * t;
            float d4 = 5f * t * t * t * t;
            float dx = d0 * (x1 - x0) + d1 * (x2 - x1) + d2 * (x3 - x2) + d3 * (x4 - x3) + d4 * (x5 - x4);
            float dy = d0 * (y1 - y0) + d1 * (y2 - y1) + d2 * (y3 - y2) + d3 * (y4 - y3) + d4 * (y5 - y4);
            if (k > 0) {
                float c1x = prevX + prevDx * h / 3f;
                float c1y = prevY + prevDy * h / 3f;
                float c2x = px - dx * h / 3f;
                float c2y = py - dy * h / 3f;
                p.cubicTo(c1x, c1y, c2x, c2y, px, py);
            }
            prevX = px;
            prevY = py;
            prevDx = dx;
            prevDy = dy;
        }
    }

    private static float f(String s) {
        return Float.parseFloat(s);
    }
}
