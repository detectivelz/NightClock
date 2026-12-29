package com.nightclock.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.SeekBar;

/**
 * Material 3 slider drawn on top of SeekBar (so all existing SeekBar listeners keep working):
 * 16 dp rounded track, 6 dp gap around a 4 x 44 dp handle and a small stop indicator dot.
 */
public class M3SeekBar extends SeekBar {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final float d;

    public M3SeekBar(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setSplitTrack(false);
        try {
            setProgressDrawable(null);
        } catch (Throwable ignored) {
        }
        try {
            setThumb(null);
        } catch (Throwable ignored) {
        }
        int pad = Math.round(8f * d);
        setPadding(getPaddingLeft() + pad, getPaddingTop(), getPaddingRight() + pad, getPaddingBottom());
        setMinimumHeight(Math.round(48f * d));
    }

    @Override
    protected synchronized void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int h = Math.max(getMeasuredHeight(), Math.round(48f * d));
        setMeasuredDimension(getMeasuredWidth(), resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        final int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        final float cy = h / 2f;
        final float x0 = getPaddingLeft(), x1 = w - getPaddingRight();
        if (x1 - x0 < 4f * d) return;
        final int max = getMax();
        final float frac = max > 0 ? Ui.clamp(getProgress() / (float) max, 0f, 1f) : 0f;
        final float hx = x0 + frac * (x1 - x0);
        final float r = 8f * d;          // track thickness 16 dp
        final float gap = 6f * d;        // gap between handle and track
        final float half = 2f * d;       // handle half width (4 dp)

        // inactive segment (right of the handle)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(M3.SURFACE_HIGH);
        float rx0 = hx + half + gap;
        if (rx0 < x1 - 1f) {
            float rr = Math.min(r, (x1 - rx0) / 2f);
            rf.set(rx0, cy - r, x1, cy + r);
            canvas.drawRoundRect(rf, rr, rr, paint);
            // stop indicator dot at the end of the track
            paint.setColor(M3.OUTLINE);
            canvas.drawCircle(x1 - r, cy, 2f * d, paint);
        }

        // active segment (left of the handle)
        paint.setColor(M3.PRIMARY);
        float ax1 = hx - half - gap;
        if (ax1 > x0 + 1f) {
            float rr = Math.min(r, (ax1 - x0) / 2f);
            rf.set(x0, cy - r, ax1, cy + r);
            canvas.drawRoundRect(rf, rr, rr, paint);
        }

        // handle 4 x 44 dp
        rf.set(hx - half, cy - 22f * d, hx + half, cy + 22f * d);
        canvas.drawRoundRect(rf, half, half, paint);
    }
}
