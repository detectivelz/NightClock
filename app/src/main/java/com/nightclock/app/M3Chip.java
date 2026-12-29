package com.nightclock.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Material 3 filter chip: 32 dp tall, 8 dp corners, 1 dp outline when unselected, tonal
 * secondary container with a leading check mark when selected.
 */
public class M3Chip extends View {
    private static final float HEIGHT_DP = 32f, RADIUS_DP = 8f, PAD_DP = 14f, ICON_DP = 18f, GAP_DP = 8f, TOUCH_DP = 44f;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path check = new Path();
    private final RectF rf = new RectF();
    private final float d;
    private String label = "";
    private boolean checked = false;
    private float textW = 0f;

    public M3Chip(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        textPaint.setTypeface(Ui.medium());
        textPaint.setTextSize(14f * c.getResources().getDisplayMetrics().scaledDensity);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        setClickable(true);
        setFocusable(true);
    }

    public void setLabel(String s) {
        label = s == null ? "" : s;
        textW = textPaint.measureText(label);
        requestLayout();
        invalidate();
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean v) {
        if (checked == v) return;
        checked = v;
        requestLayout();
        invalidate();
    }

    private float desiredWidth() {
        return (PAD_DP + (checked ? ICON_DP + GAP_DP : 0f)) * d + textW + PAD_DP * d;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(Math.round(desiredWidth()), widthSpec),
                resolveSize(Math.round(TOUCH_DP * d), heightSpec));
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        final float top = (h - HEIGHT_DP * d) / 2f, bottom = top + HEIGHT_DP * d;
        final float r = RADIUS_DP * d;

        if (checked) {
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(M3.SECONDARY_CONTAINER);
            rf.set(0, top, w, bottom);
            canvas.drawRoundRect(rf, r, r, fill);
        } else {
            fill.setStyle(Paint.Style.STROKE);
            fill.setStrokeWidth(1f * d);
            fill.setColor(M3.OUTLINE);
            float in = 0.5f * d;
            rf.set(in, top + in, w - in, bottom - in);
            canvas.drawRoundRect(rf, r - in, r - in, fill);
        }
        if (isPressed()) {
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(M3.alpha(M3.ON_SURFACE, 0x1F));
            rf.set(0, top, w, bottom);
            canvas.drawRoundRect(rf, r, r, fill);
        }

        float tx = PAD_DP * d;
        if (checked) {
            float ix = PAD_DP * d, iy = (top + bottom) / 2f - ICON_DP * d / 2f, s = ICON_DP * d / 18f;
            check.reset();
            check.moveTo(ix + 2.6f * s, iy + 9.2f * s);
            check.lineTo(ix + 7.0f * s, iy + 13.4f * s);
            check.lineTo(ix + 15.2f * s, iy + 4.6f * s);
            iconPaint.setStrokeWidth(2.2f * d);
            iconPaint.setColor(M3.ON_SECONDARY_CONTAINER);
            canvas.drawPath(check, iconPaint);
            tx += (ICON_DP + GAP_DP) * d;
        }
        textPaint.setColor(checked ? M3.ON_SECONDARY_CONTAINER : M3.ON_SURFACE_VARIANT);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = (top + bottom) / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, tx, baseline, textPaint);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.CheckBox");
        info.setCheckable(true);
        info.setChecked(checked);
        info.setText(label);
    }

    @Override
    public void onInitializeAccessibilityEvent(AccessibilityEvent event) {
        super.onInitializeAccessibilityEvent(event);
        event.setClassName("android.widget.CheckBox");
        event.setChecked(checked);
    }
}
