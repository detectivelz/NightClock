package com.nightclock.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.view.View;

/**
 * Material 3 floating action button (56 dp, 16 dp rounded square, primary container, 3 dp
 * elevation, ripple) with a filled 8-tooth gear icon. The only entry into the settings panel.
 */
public class GearButton extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path gear = new Path();
    private final float d;

    public GearButton(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(true);
        setContentDescription(Lang.t("设置", "Settings"));
        setBackground(Ui.ripple(c, M3.PRIMARY_CONTAINER, 16f, M3.alpha(M3.ON_PRIMARY_CONTAINER, 0x33)));
        if (Build.VERSION.SDK_INT >= 21) {
            setElevation(3f * d);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        final float cx = w / 2f, cy = h / 2f;
        // 24 dp icon centred in the FAB: filled gear silhouette (8 rounded teeth) with a round hole.
        final float s = 24f * d / 24f;   // 24-unit design grid rendered at 24 dp
        final float rOut = 10.4f, rBody = 7.6f, rHole = 3.1f;
        final int teeth = 8;
        final float period = 360f / teeth, halfTooth = 12f, soft = 3.5f;
        final int steps = 360;
        gear.reset();
        gear.setFillType(Path.FillType.EVEN_ODD);
        for (int i = 0; i < steps; i++) {
            float ang = i * 360f / steps;
            float phase = ang % period;
            float dist = Math.abs(phase - period / 2f);
            float k;
            if (dist <= halfTooth - soft) k = 1f;
            else if (dist >= halfTooth + soft) k = 0f;
            else {
                float u = (halfTooth + soft - dist) / (2f * soft);
                k = u * u * (3f - 2f * u);
            }
            float r = (rBody + (rOut - rBody) * k) * s;
            double a = Math.toRadians(ang - 90f);
            float x = (float) (Math.cos(a) * r), y = (float) (Math.sin(a) * r);
            if (i == 0) gear.moveTo(x, y);
            else gear.lineTo(x, y);
        }
        gear.close();
        gear.addCircle(0f, 0f, rHole * s, Path.Direction.CW);
        canvas.save();
        canvas.translate(cx, cy);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(M3.ON_PRIMARY_CONTAINER);
        canvas.drawPath(gear, paint);
        canvas.restore();
    }
}
