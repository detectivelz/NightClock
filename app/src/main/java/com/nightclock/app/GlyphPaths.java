package com.nightclock.app;

import android.content.Context;
import android.graphics.Path;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * Bezier outlines for the reference-digit clock styles (BUTANO / GOODGIRL / SERIF).
 *
 * The outlines are traced from ref/ref_digits_*.png by tools/make_digit_paths.py and stored as text
 * assets in assets/digits/&lt;name&gt;.txt: one line with the digit (0-9) followed by one line of
 * path commands (M / L / C / Z). Coordinates are in design units where the nominal digit ink height
 * is 1000 units, y points down, x = 0 is the cell centre line and y = 0 the nominal ink top (round
 * digits may overshoot a few units above or below). Drawing the paths as vectors keeps every edge
 * smooth at any size.
 */
final class GlyphPaths {
    static final float UNITS = 1000f;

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
        while (i < t.length) {
            String c = t[i++];
            if (c.equals("M")) {
                p.moveTo(f(t[i++]), f(t[i++]));
            } else if (c.equals("L")) {
                p.lineTo(f(t[i++]), f(t[i++]));
            } else if (c.equals("C")) {
                p.cubicTo(f(t[i++]), f(t[i++]), f(t[i++]), f(t[i++]), f(t[i++]), f(t[i++]));
            } else if (c.equals("Z")) {
                p.close();
            }
        }
        return p;
    }

    private static float f(String s) {
        return Float.parseFloat(s);
    }
}
