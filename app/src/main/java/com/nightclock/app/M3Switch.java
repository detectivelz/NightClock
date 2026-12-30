package com.nightclock.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Material 3 switch: 52 x 32 dp track, 2 dp outline when off, animated handle that grows from
 * 16 dp to 24 dp with a check mark when on.
 */
public class M3Switch extends View {
    public interface OnCheckedChangeListener {
        void onCheckedChanged(M3Switch sw, boolean isChecked);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path check = new Path();
    private final RectF rf = new RectF();
    private final float d;
    private boolean checked = false;
    private float anim = 0f;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;

    public M3Switch(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(true);
        setContentDescription(Lang.t("开关", "Switch"));
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        listener = l;
    }

    public boolean isChecked() {
        return checked;
    }

    /** Sets the state without notifying the listener (used while binding prefs to the UI). */
    public void setChecked(boolean v) {
        if (checked == v) return;
        checked = v;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        anim = v ? 1f : 0f;
        invalidate();
    }

    /** Flips the state, animates and notifies the listener. Called from the switch or its row. */
    public void toggle() {
        checked = !checked;
        animateTo(checked ? 1f : 0f);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
        if (listener != null) listener.onCheckedChanged(this, checked);
    }

    private void animateTo(float target) {
        if (animator != null) animator.cancel();
        if (getWindowToken() == null) {
            anim = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(anim, target);
        animator.setDuration(180L);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                anim = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        toggle();
        return true;
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(Math.round(52f * d), widthSpec), resolveSize(Math.round(48f * d), heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        final float t = anim;
        final float left = (w - 52f * d) / 2f, top = (h - 32f * d) / 2f;
        final float right = left + 52f * d, bottom = top + 32f * d;
        final float cy = (top + bottom) / 2f;
        final float r = 16f * d;

        // track: surface container highest -> primary
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(M3.blend(M3.SURFACE_HIGHEST, M3.PRIMARY, t));
        rf.set(left, top, right, bottom);
        canvas.drawRoundRect(rf, r, r, paint);

        // 2 dp outline of the off state, fading out as the switch turns on
        int outlineA = Math.round(255 * (1f - t));
        if (outlineA > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * d);
            paint.setColor(M3.alpha(M3.OUTLINE, outlineA));
            float in = 1f * d;
            rf.set(left + in, top + in, right - in, bottom - in);
            canvas.drawRoundRect(rf, r - in, r - in, paint);
        }

        // handle: outline (16 dp) -> on-primary (24 dp), 8 dp from the leading edge, 4 dp from the trailing edge
        final float thumbR = (8f + 4f * t) * d;
        final float cx = (left + 16f * d) + (right - left - 32f * d) * t;
        if (isPressed()) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(M3.alpha(M3.ON_SURFACE, 0x1F));
            canvas.drawCircle(cx, cy, 20f * d, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(M3.blend(M3.OUTLINE, M3.ON_PRIMARY, t));
        canvas.drawCircle(cx, cy, thumbR, paint);

        // check mark inside the handle, revealed as the handle grows
        float iconA = Ui.clamp((t - 0.35f) / 0.65f, 0f, 1f);
        if (iconA > 0.01f) {
            check.reset();
            check.moveTo(cx - 4.4f * d, cy + 0.3f * d);
            check.lineTo(cx - 1.3f * d, cy + 3.4f * d);
            check.lineTo(cx + 4.6f * d, cy - 3.4f * d);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(M3.alpha(M3.ON_PRIMARY_CONTAINER, Math.round(255 * iconA)));
            canvas.drawPath(check, paint);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(checked);
    }

    @Override
    public void onInitializeAccessibilityEvent(AccessibilityEvent event) {
        super.onInitializeAccessibilityEvent(event);
        event.setClassName("android.widget.Switch");
        event.setChecked(checked);
    }
}
