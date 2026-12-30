package com.nightclock.app;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.Calendar;

/**
 * The clock itself. Full-screen pure black activity that:
 *  - keeps the screen awake while a display window is active,
 *  - dims / brightens the panel from the ambient light sensor down to 1/255,
 *  - hides the clock outside the configured time window,
 *  - can act as the device's home launcher so nothing else interrupts it.
 */
public class ClockActivity extends Activity implements SensorEventListener {
    public static final String EXTRA_WAKE = "com.nightclock.app.extra.WAKE";

    private static final int MATCH = FrameLayout.LayoutParams.MATCH_PARENT;
    /** Minimum brightness used while settings / the gear button are visible. */
    private static final float UI_BRIGHTNESS_FLOOR = 0.32f;
    /** 1/255: the lowest non-zero backlight step a window can request. */
    private static final float ABSOLUTE_MIN_BRIGHTNESS = 1f / 255f;
    /** Time constant (seconds) of the fast low-pass filter on the ambient light reading (log10 lux). */
    private static final float LUX_TAU = 0.5f;
    /**
     * Anti-flicker for auto brightness: a change of the ambient reading has to persist for this long
     * (and stay outside AUTO_DEADBAND) before it may move the backlight. Passing shadows, a hand waving
     * over the phone or sensor noise therefore never make the screen flicker.
     */
    private static final long AUTO_HOLD_MS = 2500L;
    /** Auto-brightness dead band in window-brightness units (about 3 of 255 backlight steps). */
    private static final float AUTO_DEADBAND = 3f / 255f;
    /** Fade time constant (seconds) while the brightness follows the ambient light: slow and calm. */
    private static final float AUTO_FADE_TAU = 1.1f;
    /** Fade time constant (seconds) for UI-driven changes (settings / gear floor, schedule, fixed brightness). */
    private static final float UI_FADE_TAU = 0.22f;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Prefs prefs;

    private FrameLayout root;
    private ClockView clockView;
    private FrameLayout controlsContainer;
    private GearButton gearButton;
    private SettingsPanel settingsPanel;

    // charging limiter (root)
    private ChargingController charging;
    private int batteryLevel = -1;

    private boolean resumed = false;
    private boolean settingsOpen = false;
    private boolean controlsVisible = false;
    private boolean windowActive = false;
    private boolean pendingWake = false;

    // ambient light
    private SensorManager sensorManager;
    private Sensor lightSensor;
    private boolean hasSensor = false;
    private float smoothedLogLux = Float.NaN;   // fast low-pass of the sensor reading (shown as 环境光)
    private float settledLogLux = Float.NaN;    // debounced value that actually drives the auto brightness
    private boolean autoTracking = true;        // true while a confirmed change is being followed
    private long autoPendingSince = -1L;        // uptime when the reading left the dead band, -1 = inside it
    private float lastLux = 0f;
    private long lastSensorNs = 0L;

    // brightness fade
    private float targetBrightness = ABSOLUTE_MIN_BRIGHTNESS;
    private float appliedBrightness = Float.NaN;
    private float fadeTau = UI_FADE_TAU;
    private long lastFadeMs = 0L;

    private PowerManager.WakeLock wakeLock;
    private KeyguardManager.KeyguardLock keyguardLock;

    // ======================================================================
    // Creating the window and views
    // ======================================================================
    public static Intent intentFor(android.content.Context ctx, boolean wake) {
        Intent i = new Intent(ctx, ClockActivity.class);
        i.setAction(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        if (wake) i.putExtra(EXTRA_WAKE, true);
        return i;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.init(getApplicationContext());
        prefs = new Prefs(this);
        Lang.apply(prefs.getLanguage());
        charging = new ChargingController(this);
        charging.setListener(new Runnable() {
            @Override
            public void run() {
                refreshChargingUi();
            }
        });
        pendingWake = getIntent() != null && getIntent().getBooleanExtra(EXTRA_WAKE, false);
        setupWindow();
        buildUi();
        windowActive = computeWindowActive();
        clockView.setClockVisible(windowActive);
        clockView.setTime(Calendar.getInstance());
        applySettingsToViews();
        applyOrientation();
        updateKeepAwake();
        if (Build.VERSION.SDK_INT >= 33) Api33.registerBack(this);
    }

    @SuppressWarnings("deprecation")
    private void setupWindow() {
        Window w = getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        // Show on top of the lock screen instead of requiring an unlock.
        w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        applyImmersive();
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        clockView = new ClockView(this);
        root.addView(clockView, new FrameLayout.LayoutParams(MATCH, MATCH));

        controlsContainer = new FrameLayout(this);
        gearButton = new GearButton(this);
        gearButton.setContentDescription(Lang.t("设置", "Settings"));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                Ui.dp(this, 56), Ui.dp(this, 56), Gravity.BOTTOM | Gravity.END);
        glp.bottomMargin = Ui.dp(this, 24);
        glp.rightMargin = Ui.dp(this, 24);
        gearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideControls();
                openSettings();
            }
        });
        controlsContainer.addView(gearButton, glp);
        controlsContainer.setVisibility(View.INVISIBLE);
        controlsContainer.setAlpha(0f);
        root.addView(controlsContainer, new FrameLayout.LayoutParams(MATCH, MATCH));

        settingsPanel = new SettingsPanel(this, prefs);
        settingsPanel.setVisibility(View.GONE);
        root.addView(settingsPanel, new FrameLayout.LayoutParams(MATCH, MATCH));

        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onScreenTap();
            }
        });

        setContentView(root);
    }

    // ======================================================================
    // Full screen / immersive mode
    // ======================================================================
    private void applyImmersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.applyImmersive(getWindow());
        } else {
            applyLegacyImmersive();
        }
    }

    @SuppressWarnings("deprecation")
    private void applyLegacyImmersive() {
        View decor = getWindow().getDecorView();
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        decor.setSystemUiVisibility(flags);
    }

    private static class Api30 {
        static void applyImmersive(Window w) {
            try {
                w.setDecorFitsSystemWindows(false);
                // PhoneWindow.getInsetsController() throws a NullPointerException when the
                // decor view has not been installed yet (it is null until getDecorView() or
                // setContentView() runs). onCreate() calls this before the content view is
                // set, so make sure the decor exists first and never let this crash the clock;
                // onWindowFocusChanged() / onResume() call it again once attached.
                View decor = w.getDecorView();
                WindowInsetsController c = decor.getWindowInsetsController();
                if (c == null) c = w.getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (clockView != null) clockView.invalidate();
        applyImmersive();
    }

    // ======================================================================
    // Lifecycle
    // ======================================================================
    @Override
    protected void onResume() {
        super.onResume();
        // An implicit HOME request (what the Home key turns into on some ROMs, MIUI included)
        // is routed back to this task whenever it exists, even when another launcher is the
        // default home. If we are not the default home, hand the request over instead of
        // trapping the user in the clock. Also drop any stale "preferred HOME activity" record
        // that still names us (MIUI leaves one behind after switching the default launcher back).
        boolean defaultHome = isDefaultHome();
        if (!defaultHome) dropStaleHomePreference();
        if (!defaultHome && getIntent() != null && getIntent().hasCategory(Intent.CATEGORY_HOME)) {
            leaveToDefaultHome();
            return;
        }
        resumed = true;
        applyImmersive();
        applySettingsToViews();
        registerLightSensor();
        registerBatteryReceiver();
        charging.onLevel(ChargingController.readBatteryLevel(this));
        ChargingController.scheduleWatchdog(this);
        evaluateSchedule();
        if (settingsOpen) {
            settingsPanel.refreshAll();
            refreshSettingsLive();
            refreshChargingUi();
        }
        ScheduleManager.reschedule(this);
        recomputeTargetBrightness();
        appliedBrightness = targetBrightness;
        commitBrightness(appliedBrightness);
        handler.removeCallbacks(brightnessLoop);
        handler.postDelayed(brightnessLoop, 80L);
        handler.removeCallbacks(tickRunnable);
        tickRunnable.run();
        handlePendingWake();
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tickRunnable);
        handler.removeCallbacks(brightnessLoop);
        handler.removeCallbacks(hideControlsRunnable);
        if (controlsVisible && !settingsOpen) {
            controlsVisible = false;
            controlsContainer.animate().cancel();
            controlsContainer.setVisibility(View.INVISIBLE);
            controlsContainer.setAlpha(0f);
            updateKeepAwake();
        }
        unregisterLightSensor();
        unregisterBatteryReceiver();
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.hasCategory(Intent.CATEGORY_HOME) && !isDefaultHome()) {
            leaveToDefaultHome();
            return;
        }
        if (intent != null && intent.getBooleanExtra(EXTRA_WAKE, false)) pendingWake = true;
        if (resumed) {
            tickNow();
            handlePendingWake();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (charging != null) charging.shutdown();
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    /** Back handling shared by onBackPressed() (API <= 32) and the predictive-back callback (API 33+). */
    void handleBack() {
        if (settingsOpen) {
            closeSettings();
            return;
        }
        // As the default home app, Back must never leave the clock.
        if (isDefaultHome()) return;
        finish();
    }

    /** Restores the settings panel after a cancelled or finished predictive-back gesture. */
    void resetSettingsBackAnim() {
        if (settingsPanel == null) return;
        settingsPanel.setScaleX(1f);
        settingsPanel.setScaleY(1f);
        settingsPanel.setAlpha(settingsOpen ? 1f : 0f);
    }

    /** API 33+ predictive back: hands Back over to the system's OnBackInvokedDispatcher. */
    private static class Api33 {
        static void registerBack(final ClockActivity a) {
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    Api34.register(a);
                    return;
                }
                a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        new android.window.OnBackInvokedCallback() {
                            @Override
                            public void onBackInvoked() {
                                a.handleBack();
                            }
                        });
            } catch (Throwable ignored) {
            }
        }
    }

    /** API 34+ animated predictive back: the settings panel shrinks and fades as the gesture progresses. */
    private static class Api34 {
        static void register(final ClockActivity a) {
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new android.window.OnBackAnimationCallback() {
                        @Override
                        public void onBackStarted(android.window.BackEvent e) {
                            if (a.settingsOpen && a.settingsPanel != null) {
                                a.settingsPanel.setPivotX(a.settingsPanel.getWidth() / 2f);
                                a.settingsPanel.setPivotY(a.settingsPanel.getHeight() / 2f);
                            }
                        }

                        @Override
                        public void onBackProgressed(android.window.BackEvent e) {
                            if (!a.settingsOpen || a.settingsPanel == null) return;
                            float p = Ui.clamp(e.getProgress(), 0f, 1f);
                            float sc = 1f - 0.10f * p;
                            a.settingsPanel.setScaleX(sc);
                            a.settingsPanel.setScaleY(sc);
                            a.settingsPanel.setAlpha(1f - 0.5f * p);
                        }

                        @Override
                        public void onBackCancelled() {
                            a.resetSettingsBackAnim();
                        }

                        @Override
                        public void onBackInvoked() {
                            a.resetSettingsBackAnim();
                            a.handleBack();
                        }
                    });
        }
    }

    // ======================================================================
    // Clock tick and display window
    // ======================================================================
    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            tickNow();
            long delay = 1000L - (System.currentTimeMillis() % 1000L) + 12L;
            handler.postDelayed(this, delay);
        }
    };

    private void tickNow() {
        Calendar now = Calendar.getInstance();
        clockView.setTime(now);
        evaluateSchedule();
        if (charging != null && batteryLevel >= 0) charging.onLevel(batteryLevel);
        if (settingsOpen) {
            settingsPanel.onTick(now, getDisplayLux(), getAutoResult255(), hasSensor);
        }
    }

    private boolean computeWindowActive() {
        if (!prefs.isScheduleEnabled()) return true;
        Calendar now = Calendar.getInstance();
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return ScheduleManager.isInWindow(prefs.getStartMinute(), prefs.getEndMinute(), nowMin);
    }

    private void evaluateSchedule() {
        boolean active = computeWindowActive();
        if (active == windowActive) return;
        windowActive = active;
        if (windowActive) {
            onEnterWindow();
        } else {
            onLeaveWindow();
        }
        updateKeepAwake();
        recomputeTargetBrightness();
        ScheduleManager.reschedule(this);
    }

    private void onEnterWindow() {
        clockView.setClockVisible(true);
        releaseKeyguardIfNeeded();
        applyImmersive();
    }

    private void onLeaveWindow() {
        // Outside the display window the clock simply goes dark (black, dimmest backlight) but the
        // screen is NOT released to the system timeout: once the system switches the screen off there
        // is no dependable way to light it up again, so the window would never start.
        hideControls();
        clockView.setClockVisible(false);
        restoreKeyguard();
    }

    /**
     * The screen must never time out by the system while this activity is in front — inside AND
     * outside the display window (with a display schedule the screen stays on, black and at the
     * dimmest backlight, until the window starts again). FLAG_KEEP_SCREEN_ON is therefore always set;
     * the system still honours a manual press of the power button, and the scheduled wake alarm
     * remains as a fallback for that case.
     */
    private void updateKeepAwake() {
        Window w = getWindow();
        if ((w.getAttributes().flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) == 0) {
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    // ======================================================================
    // Waking the screen at window start
    // ======================================================================
    @SuppressWarnings("deprecation")
    private void handlePendingWake() {
        if (!pendingWake) return;
        pendingWake = false;
        if (!windowActive) return;

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        releaseKeyguardIfNeeded();
        applyImmersive();

        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                if (wakeLock == null) {
                    wakeLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                            | PowerManager.ACQUIRE_CAUSES_WAKEUP
                            | PowerManager.ON_AFTER_RELEASE, "NightClock:wake");
                    wakeLock.setReferenceCounted(false);
                }
                wakeLock.acquire(6000L);
            }
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void releaseKeyguardIfNeeded() {
        // Before Android 5.0 the show-when-locked flag alone does not dismiss a keyguard.
        if (Build.VERSION.SDK_INT >= 21) return;
        if (!windowActive) return;
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km != null && km.inKeyguardRestrictedInputMode()) {
                if (keyguardLock == null) keyguardLock = km.newKeyguardLock("NightClock");
                keyguardLock.disableKeyguard();
            }
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void restoreKeyguard() {
        if (keyguardLock != null) {
            try {
                keyguardLock.reenableKeyguard();
            } catch (Exception ignored) {
            }
        }
    }

    // ======================================================================
    // Ambient light sensor
    // ======================================================================
    private void registerLightSensor() {
        try {
            if (sensorManager == null) {
                sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
            }
            if (lightSensor == null && sensorManager != null) {
                lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
            }
            hasSensor = lightSensor != null;
            if (hasSensor) {
                sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL);
            }
        } catch (Exception e) {
            hasSensor = false;
        }
    }

    private void unregisterLightSensor() {
        if (sensorManager != null) {
            try {
                sensorManager.unregisterListener(this);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.sensor == null || event.sensor.getType() != Sensor.TYPE_LIGHT) return;
        float lux = 0f;
        if (event.values != null && event.values.length > 0 && !Float.isNaN(event.values[0])) {
            lux = Math.max(0f, event.values[0]);
        }
        lastLux = lux;
        float logLux = (float) Math.log10(lux + 1.0);
        long nowNs = event.timestamp > 0L ? event.timestamp : SystemClock.elapsedRealtimeNanos();
        if (Float.isNaN(smoothedLogLux)) {
            smoothedLogLux = logLux;
        } else {
            float dt = lastSensorNs > 0L ? (nowNs - lastSensorNs) / 1.0e9f : 0.2f;
            dt = Ui.clamp(dt, 0.01f, 2f);
            float alpha = 1f - (float) Math.exp(-dt / LUX_TAU);
            smoothedLogLux += (logLux - smoothedLogLux) * alpha;
        }
        lastSensorNs = nowNs;

        recomputeTargetBrightness();
        if (settingsOpen) refreshSettingsLive();
    }

    /**
     * Debounce for auto brightness (runs every brightness tick). The fast-filtered reading only
     * becomes the "settled" value that drives the screen once it has stayed outside a small dead band
     * around the settled value for AUTO_HOLD_MS. Afterwards the settled value keeps following the
     * reading until the difference falls back inside half the dead band, where it locks again.
     * Returns true when the settled value changed.
     */
    private boolean updateSettledLux() {
        if (Float.isNaN(smoothedLogLux)) return false;
        if (Float.isNaN(settledLogLux)) {
            settledLogLux = smoothedLogLux;
            autoTracking = true;
            autoPendingSince = -1L;
            return true;
        }
        float cand = brightnessForLogLux(smoothedLogLux);
        float settled = brightnessForLogLux(settledLogLux);
        float diff = Math.abs(cand - settled);
        long now = SystemClock.uptimeMillis();
        if (autoTracking) {
            if (diff < AUTO_DEADBAND * 0.5f) {
                autoTracking = false;
                autoPendingSince = -1L;
                return false;
            }
            settledLogLux = smoothedLogLux;
            return true;
        }
        if (diff < AUTO_DEADBAND) {
            autoPendingSince = -1L;
            return false;
        }
        if (autoPendingSince < 0L) autoPendingSince = now;
        if (now - autoPendingSince >= AUTO_HOLD_MS) {
            autoTracking = true;
            settledLogLux = smoothedLogLux;
            autoPendingSince = -1L;
            return true;
        }
        return false;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    // ======================================================================
    // Brightness
    // ======================================================================
    /** Auto-brightness curve: log10 lux (dark..bright threshold) -> window brightness 0..1. */
    private float brightnessForLogLux(float logLux) {
        int minB = prefs.getMinBrightness();
        int maxB = Math.max(prefs.getMaxBrightness(), minB);
        float t = 0f;
        if (!Float.isNaN(logLux)) {
            double ld = Math.log10(prefs.getDarkLux() + 1.0);
            double lb = Math.log10(Math.max(prefs.getBrightLux(), prefs.getDarkLux() + 1) + 1.0);
            double denom = Math.max(0.05, lb - ld);
            t = (float) ((logLux - ld) / denom);
            t = Ui.clamp(t, 0f, 1f);
        }
        float b = minB + (maxB - minB) * t; // 0..255
        return Ui.clamp(b / 255f, ABSOLUTE_MIN_BRIGHTNESS, 1f);
    }

    /** Auto brightness from the debounced (settled) light value. */
    private float computeAutoBrightness01() {
        return brightnessForLogLux(Float.isNaN(settledLogLux) ? smoothedLogLux : settledLogLux);
    }

    private void recomputeTargetBrightness() {
        float t;
        float tau;
        if (settingsOpen || controlsVisible) {
            // Settings and the gear button must stay readable, even outside the display window.
            t = UI_BRIGHTNESS_FLOOR;
            tau = UI_FADE_TAU;
        } else if (!windowActive) {
            // Outside the display window: black screen at the dimmest backlight step; the screen stays
            // on (FLAG_KEEP_SCREEN_ON is never dropped) so the start of the window only has to show the clock.
            t = prefs.getMinBrightness() / 255f;
            tau = UI_FADE_TAU;
        } else if (prefs.isAutoBrightness()) {
            if (hasSensor && !Float.isNaN(smoothedLogLux)) {
                t = computeAutoBrightness01();
                tau = AUTO_FADE_TAU;
            } else {
                t = Math.max(prefs.getMinBrightness(), prefs.getFixedBrightness()) / 255f;
                tau = UI_FADE_TAU;
            }
        } else {
            t = prefs.getFixedBrightness() / 255f;
            tau = UI_FADE_TAU;
        }
        fadeTau = tau;
        targetBrightness = Ui.clamp(t, ABSOLUTE_MIN_BRIGHTNESS, 1f);
    }

    private final Runnable brightnessLoop = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            // 1) debounce the ambient reading (delay + dead band) and update the target when it settles
            if (updateSettledLux()) recomputeTargetBrightness();
            // 2) ease the backlight toward the target: slow and calm for ambient changes, brisk for UI
            long now = SystemClock.uptimeMillis();
            float dt = lastFadeMs > 0L ? (now - lastFadeMs) / 1000f : 0.08f;
            lastFadeMs = now;
            dt = Ui.clamp(dt, 0.01f, 0.5f);
            float diff = targetBrightness - appliedBrightness;
            if (Math.abs(diff) > 0.0006f) {
                float next;
                if (Math.abs(diff) < 0.004f) {
                    // Snap once within one 255-step so the minimum (1/255) is reached exactly.
                    next = targetBrightness;
                } else {
                    float k = 1f - (float) Math.exp(-dt / fadeTau);
                    next = appliedBrightness + diff * k;
                }
                appliedBrightness = next;
                commitBrightness(next);
            }
            handler.postDelayed(this, 80L);
        }
    };

    private void commitBrightness(float b) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        if (Math.abs(lp.screenBrightness - b) < 0.0004f) return;
        lp.screenBrightness = b;
        try {
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    float getDisplayLux() {
        if (!hasSensor || Float.isNaN(smoothedLogLux)) return Float.NaN;
        return (float) (Math.pow(10.0, smoothedLogLux) - 1.0);
    }

    int getAutoResult255() {
        if (hasSensor && !Float.isNaN(smoothedLogLux)) {
            return Math.round(computeAutoBrightness01() * 255f);
        }
        return Math.max(prefs.getMinBrightness(), prefs.getFixedBrightness());
    }

    // ======================================================================
    // On-screen controls: a tap shows / hides the gear button, the only way into settings
    // ======================================================================
    private final Runnable hideControlsRunnable = new Runnable() {
        @Override
        public void run() {
            hideControls();
        }
    };

    private void onScreenTap() {
        if (settingsOpen) return;
        if (controlsVisible) hideControls();
        else showControls();
    }

    private void showControls() {
        if (settingsOpen || controlsVisible) return;
        controlsVisible = true;
        controlsContainer.animate().cancel();
        controlsContainer.setVisibility(View.VISIBLE);
        controlsContainer.animate().alpha(1f).setDuration(180L).start();
        handler.removeCallbacks(hideControlsRunnable);
        handler.postDelayed(hideControlsRunnable, 6000L);
        updateKeepAwake();
        recomputeTargetBrightness();
    }

    private void hideControls() {
        if (!controlsVisible) return;
        controlsVisible = false;
        handler.removeCallbacks(hideControlsRunnable);
        controlsContainer.animate().cancel();
        controlsContainer.animate().alpha(0f).setDuration(220L).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (!controlsVisible) controlsContainer.setVisibility(View.INVISIBLE);
            }
        }).start();
        updateKeepAwake();
        recomputeTargetBrightness();
    }

    void openSettings() {
        if (settingsOpen) return;
        settingsOpen = true;
        if (controlsVisible) {
            controlsVisible = false;
            handler.removeCallbacks(hideControlsRunnable);
            controlsContainer.animate().cancel();
            controlsContainer.setVisibility(View.INVISIBLE);
            controlsContainer.setAlpha(0f);
        }
        applySettingsToViews();
        settingsPanel.refreshAll();
        refreshSettingsLive();
        refreshChargingUi();
        settingsPanel.setScaleX(1f);
        settingsPanel.setScaleY(1f);
        settingsPanel.setAlpha(0f);
        settingsPanel.setTranslationY(Ui.dp(this, 28));
        settingsPanel.setVisibility(View.VISIBLE);
        settingsPanel.animate().alpha(1f).translationY(0f).setDuration(260L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        updateKeepAwake();
        recomputeTargetBrightness();
    }

    void closeSettings() {
        if (!settingsOpen) return;
        settingsOpen = false;
        settingsPanel.animate().cancel();
        settingsPanel.setVisibility(View.GONE);
        settingsPanel.setTranslationY(0f);
        settingsPanel.setScaleX(1f);
        settingsPanel.setScaleY(1f);
        settingsPanel.setAlpha(0f);
        applySettingsToViews();
        updateKeepAwake();
        recomputeTargetBrightness();
        ScheduleManager.reschedule(this);
        tickNow();
        applyImmersive();
    }

    private void refreshSettingsLive() {
        if (settingsOpen && settingsPanel != null) {
            settingsPanel.onTick(Calendar.getInstance(), getDisplayLux(), getAutoResult255(), hasSensor);
        }
    }

    // ======================================================================
    // Settings -> UI synchronisation
    // ======================================================================
    void onColorChanged() {
        applySettingsToViews();
    }

    /**
     * The language chip was tapped: switch the active language and rebuild the settings panel in place so
     * every label (and the clock's date line) appears in the new language while the settings stay open.
     */
    void onLanguageChanged() {
        Lang.apply(prefs.getLanguage());
        if (root == null) return;
        if (settingsPanel != null) root.removeView(settingsPanel);
        settingsPanel = new SettingsPanel(this, prefs);
        settingsPanel.setVisibility(View.GONE);
        root.addView(settingsPanel, new FrameLayout.LayoutParams(MATCH, MATCH));
        applySettingsToViews();
        if (settingsOpen) {
            settingsPanel.refreshAll();
            settingsPanel.setVisibility(View.VISIBLE);
            settingsPanel.setAlpha(1f);
            settingsPanel.setTranslationY(0f);
            refreshSettingsLive();
            refreshChargingUi();
        }
        if (clockView != null) tickNow();
    }

    void onPrefsChanged() {
        applySettingsToViews();
        applyOrientation();
        evaluateSchedule();
        updateKeepAwake();
        recomputeTargetBrightness();
        ScheduleManager.reschedule(this);
        clockView.invalidate();
        refreshSettingsLive();
    }

    private void applySettingsToViews() {
        if (clockView == null) return;
        int color = prefs.getColor();
        boolean sec = prefs.isShowSeconds();
        boolean date = prefs.isShowDate();
        boolean year = prefs.isShowYear();
        boolean timeOnly = prefs.isTimeOnly();
        boolean h24 = prefs.isUse24Hour();
        int style = prefs.getClockStyle();
        boolean colonBlink = prefs.isColonBlink();

        clockView.setColor(color);
        clockView.setShowSeconds(sec);
        clockView.setShowDate(date);
        clockView.setShowYear(year);
        clockView.setTimeOnly(timeOnly);
        clockView.setUse24Hour(h24);
        clockView.setClockStyle(style);
        clockView.setColonBlink(colonBlink);
        clockView.setClockScale(prefs.getClockScalePercent() / 100f);
        clockView.setAntiBurnIn(prefs.isAntiBurnIn());
        clockView.setClockVisible(windowActive);

        if (settingsPanel != null && settingsPanel.getPreviewClock() != null) {
            ClockView pv = settingsPanel.getPreviewClock();
            pv.setPreviewMode(true);
            pv.setAntiBurnIn(false);
            pv.setColor(color);
            pv.setShowSeconds(sec);
            pv.setShowDate(date);
            pv.setShowYear(year);
            pv.setTimeOnly(timeOnly);
            pv.setUse24Hour(h24);
            pv.setClockStyle(style);
            pv.setColonBlink(colonBlink);
            pv.setClockScale(prefs.getClockScalePercent() / 100f);
            pv.setClockVisible(true);
        }
    }

    private void applyOrientation() {
        int o = prefs.getOrientation();
        int want;
        if (o == Prefs.ORIENT_PORTRAIT) want = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        else if (o == Prefs.ORIENT_LANDSCAPE) want = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        else want = ActivityInfo.SCREEN_ORIENTATION_SENSOR;
        if (getRequestedOrientation() != want) {
            try {
                setRequestedOrientation(want);
            } catch (Exception ignored) {
            }
        }
    }

    // ======================================================================
    // Charging limiter (root): 80 % stop / 20 % resume
    // ======================================================================
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (level < 0 || scale <= 0) return;
            int pct = Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
            batteryLevel = pct;
            if (charging != null) charging.onLevel(pct);
            refreshChargingUi();
        }
    };

    private void registerBatteryReceiver() {
        try {
            Intent sticky = registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (sticky != null) batteryReceiver.onReceive(this, sticky);
        } catch (Exception ignored) {
        }
    }

    private void unregisterBatteryReceiver() {
        try {
            unregisterReceiver(batteryReceiver);
        } catch (Exception ignored) {
        }
    }

    private void refreshChargingUi() {
        if (settingsOpen && settingsPanel != null && charging != null) {
            settingsPanel.updateChargingStatus(batteryLevel, charging.getStatusText(batteryLevel));
        }
    }

    void onChargingSwitchChanged(boolean enabled) {
        if (enabled) charging.requestEnable();
        else charging.requestDisable();
        refreshChargingUi();
    }

    void onChargingRecheck() {
        int level = ChargingController.readBatteryLevel(this);
        if (level >= 0) batteryLevel = level;
        charging.onLevel(level);
        charging.requestRecheck();
        refreshChargingUi();
    }

    // ======================================================================
    // System helpers used by the settings panel
    // ======================================================================
    boolean isDefaultHome() {
        // Android 10+ keeps the default launcher in the HOME role. Ask the role manager first:
        // some ROMs (MIUI) keep a stale "preferred activity" for this app as well, which makes
        // resolveActivity() keep naming us even after the user switched back to the system launcher.
        if (Build.VERSION.SDK_INT >= 29) {
            int state = Api29.homeRoleState(this);
            if (state >= 0) return state == 1;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null
                    && getPackageName().equals(ri.activityInfo.packageName);
        } catch (Exception e) {
            return false;
        }
    }

    /** RoleManager helpers (API 29+), kept in a nested class so older devices never load them. */
    private static class Api29 {
        /** 1 = this app holds the HOME role, 0 = another app does, -1 = role manager unavailable. */
        static int homeRoleState(Context ctx) {
            try {
                android.app.role.RoleManager rm =
                        (android.app.role.RoleManager) ctx.getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                    return rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME) ? 1 : 0;
                }
            } catch (Throwable ignored) {
            }
            return -1;
        }
    }

    /**
     * Removes preferred-activity entries that point at this app for the HOME intent. Only ever
     * called while another app is the default launcher, so anything naming us is stale and would
     * otherwise make the system route Home requests back to the clock.
     */
    private void dropStaleHomePreference() {
        try {
            getPackageManager().clearPackagePreferredActivities(getPackageName());
        } catch (Throwable ignored) {
        }
    }

    /**
     * Brings the real default launcher (another app) to the front and closes the clock.
     * The launcher is started explicitly: an implicit HOME intent would only come back to us.
     */
    private void leaveToDefaultHome() {
        dropStaleHomePreference();
        try {
            // The role manager says we are not the default launcher, but resolveActivity() can still
            // name us because of a stale preferred-activity entry. queryIntentActivities() lists the
            // real launcher first, so take the first HOME activity that is neither us nor the
            // low-priority FallbackHome.
            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            java.util.List<ResolveInfo> homes =
                    getPackageManager().queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
            ResolveInfo best = null;
            if (homes != null) {
                for (ResolveInfo ri : homes) {
                    if (ri == null || ri.activityInfo == null) continue;
                    if (getPackageName().equals(ri.activityInfo.packageName)) continue;
                    if (ri.priority < 0) continue;
                    best = ri;
                    break;
                }
            }
            if (best != null) {
                // Start it without the HOME category so it is not slotted into the home task;
                // ACTION_MAIN + explicit component is enough for a launcher activity.
                Intent launch = new Intent(Intent.ACTION_MAIN);
                launch.setComponent(new android.content.ComponentName(
                        best.activityInfo.packageName, best.activityInfo.name));
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                startActivity(launch);
            }
        } catch (Exception ignored) {
        }
        finish();
    }

    void openHomeSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    /** Opens the system battery / power page (MIUI: 手机管家 → 电池与省电 → 设置) for the non-root battery care. */
    void openSystemBatterySettings() {
        String[][] miui = {
                {"com.miui.securitycenter.action.POWER_SETTINGS", "com.miui.securitycenter", "com.miui.powercenter.PowerSettings"},
                {"miui.intent.action.POWER_BATTERY", "com.miui.securitycenter", "com.miui.powercenter.PowerMainActivity"},
        };
        for (String[] t : miui) {
            try {
                Intent i = new Intent(t[0]);
                i.setClassName(t[1], t[2]);
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        try {
            startActivity(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName())));
                return;
            } catch (Exception ignored) {
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {
        }
    }

    boolean isIgnoringBatteryOptimizations() {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    void requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception ignored) {
        }
    }
}
