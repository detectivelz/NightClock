package com.nightclock.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Charging limiter: stops charging at 80 %, resumes charging at 20 %.
 *
 * This is only possible on rooted devices whose kernel exposes a writable charge-control sysfs node.
 * Every root operation runs on a single background thread; UI notifications are posted to the main thread.
 * A 15-minute watchdog alarm plus power-connected / battery-low broadcasts keep the limiter working
 * while the clock activity is paused or the screen is off.
 */
public class ChargingController {
    public static final String ACTION_WATCHDOG = "com.nightclock.app.action.CHARGE_WATCHDOG";
    public static final long WATCHDOG_INTERVAL_MS = 15L * 60L * 1000L;
    private static final int REQ_WATCHDOG = 1011;
    private static final long SU_TIMEOUT_MS = 12000L;
    private static final String[] SU_CANDIDATES = {
            "su", "/system/xbin/su", "/system/bin/su", "/sbin/su", "/su/bin/su", "/debug_ramdisk/su"
    };

    private static final int STATE_IDLE = 0;
    private static final int STATE_DETECTING = 1;
    private static final int STATE_READY = 2;
    private static final int STATE_NO_ROOT = 3;
    private static final int STATE_NO_NODE = 4;
    private static final int STATE_ERROR = 5;

    private final Context app;
    private final Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Object lock = new Object();

    private int state = STATE_IDLE;
    private int strategy = ChargeLogic.STRAT_NONE;
    private String node = "";
    private boolean inverted = false;
    private boolean chargingOn = true;
    private boolean busyApply = false;
    private int lastLevel = -1;
    private volatile Runnable listener;

    public ChargingController(Context context) {
        this.app = context.getApplicationContext();
        this.prefs = new Prefs(app);
    }

    public void setListener(Runnable l) {
        listener = l;
    }

    public void shutdown() {
        exec.shutdownNow();
    }

    private void notifyUi() {
        final Runnable l = listener;
        if (l != null) main.post(new Runnable() {
            @Override
            public void run() {
                l.run();
            }
        });
    }

    // ======================================================================
    // Battery level
    // ======================================================================
    public static int readBatteryLevel(Context ctx) {
        try {
            Intent i = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i != null) {
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) {
                    return Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
                }
            }
        } catch (Exception ignored) {
        }
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
                if (bm != null) {
                    int cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                    if (cap >= 0 && cap <= 100) return cap;
                }
            } catch (Exception ignored) {
            }
        }
        return -1;
    }

    public int getLastLevel() {
        synchronized (lock) {
            return lastLevel;
        }
    }

    // ======================================================================
    // Calls from the activity (main thread)
    // ======================================================================

    /**
     * Called on resume and whenever the battery level broadcast arrives. Starts detection if needed and,
     * for boolean-switch kernels, toggles charging when the level crosses 80 % / 20 %.
     */
    public void onLevel(int level) {
        if (level < 0) return;
        boolean startDetect = false;
        boolean applyNow = false;
        synchronized (lock) {
            lastLevel = level;
            if (prefs.isChargeLimitEnabled()) {
                if (state == STATE_IDLE) {
                    state = STATE_DETECTING;
                    startDetect = true;
                } else if (state == STATE_READY && strategy == ChargeLogic.STRAT_BOOL && !busyApply) {
                    if (ChargeLogic.decisionForLevel(level, strategy, chargingOn) != -1) {
                        busyApply = true;
                        applyNow = true;
                    }
                }
            }
        }
        if (startDetect) {
            notifyUi();
            exec.execute(new Runnable() {
                @Override
                public void run() {
                    doDetectAndApply();
                    notifyUi();
                }
            });
        } else if (applyNow) {
            exec.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        doApplyDecision();
                    } finally {
                        synchronized (lock) {
                            busyApply = false;
                        }
                        notifyUi();
                    }
                }
            });
        } else {
            notifyUi();
        }
    }

    /** User switched the feature on: always re-detect (asks for root if necessary) and engage. */
    public void requestEnable() {
        synchronized (lock) {
            state = STATE_DETECTING;
        }
        notifyUi();
        exec.execute(new Runnable() {
            @Override
            public void run() {
                doDetectAndApply();
                notifyUi();
            }
        });
    }

    /** "重新检测" button: same as enabling again. */
    public void requestRecheck() {
        if (prefs.isChargeLimitEnabled()) requestEnable();
    }

    /** User switched the feature off: restore charging immediately, then cancel the watchdog. */
    public void requestDisable() {
        notifyUi();
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    doDisable();
                } finally {
                    notifyUi();
                }
            }
        });
    }

    // ======================================================================
    // Background worker
    // ======================================================================
    private void doDetectAndApply() {
        if (!prefs.isChargeLimitEnabled()) {
            synchronized (lock) {
                state = STATE_IDLE;
                strategy = ChargeLogic.STRAT_NONE;
                node = "";
                inverted = false;
                chargingOn = true;
                busyApply = false;
            }
            return;
        }
        SuResult res = runSu(ChargeLogic.probeScript(ChargeLogic.DEFAULT_DIR));
        ChargeLogic.Probe p = ChargeLogic.parseProbe(res.output);

        int newState;
        if (!p.root) newState = STATE_NO_ROOT;
        else if (!p.isReady()) newState = STATE_NO_NODE;
        else newState = STATE_READY;

        synchronized (lock) {
            strategy = p.strategy;
            node = p.node;
            inverted = p.inverted;
            chargingOn = p.chargingOn;
            state = newState;
            busyApply = false;
        }
        if (newState != STATE_READY) return;

        // The switch may have been turned off while we were probing.
        if (!prefs.isChargeLimitEnabled()) {
            synchronized (lock) {
                state = STATE_IDLE;
            }
            return;
        }

        if (p.strategy == ChargeLogic.STRAT_THRESHOLDS) {
            SuResult w = runSu(ChargeLogic.thresholdScript(ChargeLogic.DEFAULT_DIR, true));
            if (!w.ok) {
                synchronized (lock) {
                    state = STATE_ERROR;
                }
            }
            scheduleWatchdog(app);
        } else {
            doApplyDecision();
        }
    }

    private void doApplyDecision() {
        int strat;
        String nd;
        boolean inv;
        boolean chOn;
        int level;
        synchronized (lock) {
            strat = strategy;
            nd = node;
            inv = inverted;
            chOn = chargingOn;
            level = lastLevel;
        }
        if (strat != ChargeLogic.STRAT_BOOL) return;
        if (level < 0) level = readBatteryLevel(app);
        if (level < 0) return;

        int decision = ChargeLogic.decisionForLevel(level, strat, chOn);
        if (decision == -1) return;

        boolean enable = decision == 1;
        SuResult w = runSu(ChargeLogic.boolWriteScript(ChargeLogic.DEFAULT_DIR, nd, enable, inv));
        synchronized (lock) {
            lastLevel = level;
            if (w.ok) {
                chargingOn = enable;
            } else {
                state = STATE_ERROR;
            }
        }
        scheduleWatchdog(app);
    }

    private void doDisable() {
        int st;
        int strat;
        String nd;
        boolean inv;
        synchronized (lock) {
            st = state;
            strat = strategy;
            nd = node;
            inv = inverted;
        }
        if (st == STATE_READY) {
            if (strat == ChargeLogic.STRAT_THRESHOLDS) {
                runSu(ChargeLogic.thresholdScript(ChargeLogic.DEFAULT_DIR, false));
            } else if (strat == ChargeLogic.STRAT_BOOL) {
                runSu(ChargeLogic.boolWriteScript(ChargeLogic.DEFAULT_DIR, nd, true, inv));
            }
        }
        synchronized (lock) {
            state = STATE_IDLE;
            strategy = ChargeLogic.STRAT_NONE;
            node = "";
            inverted = false;
            chargingOn = true;
            busyApply = false;
        }
        scheduleWatchdog(app); // cancels the alarm because the preference is already off
    }

    // ======================================================================
    // Status text for the settings panel
    // ======================================================================
    public String getStatusText(int level) {
        int lv = level >= 0 ? level : getLastLevel();
        String lvText = lv >= 0 ? Lang.t("当前电量 " + lv + "%", "Battery " + lv + "%") : Lang.t("电量读取中", "Reading battery…");
        if (!prefs.isChargeLimitEnabled()) {
            return lvText + Lang.t(" · 功能未开启（开启后才会请求 root 权限）", " · off (root is requested only when switched on)");
        }
        int st;
        int strat;
        String nd;
        boolean chOn;
        synchronized (lock) {
            st = state;
            strat = strategy;
            nd = node;
            chOn = chargingOn;
        }
        switch (st) {
            case STATE_IDLE:
                return lvText + Lang.t(" · 正在准备…", " · preparing…");
            case STATE_DETECTING:
                return lvText + Lang.t(" · 正在检测 root 权限与充电控制节点…", " · checking root access and charging control nodes…");
            case STATE_NO_ROOT:
                return lvText + Lang.t(" · 无法控制：未获得 root 权限（未 root 的手机不支持直接控制充电）", " · can't control: root access not granted (an unrooted phone cannot control charging directly)");
            case STATE_NO_NODE:
                return lvText + Lang.t(" · 无法控制：没有找到兼容的充电控制节点（机型或内核不支持）", " · can't control: no compatible charging control node found (unsupported device or kernel)");
            case STATE_ERROR:
                return lvText + Lang.t(" · 写入充电控制节点失败，请点「重新检测」", " · failed to write the charging control node — tap Recheck");
            case STATE_READY:
                if (strat == ChargeLogic.STRAT_THRESHOLDS) {
                    return lvText + Lang.t(" · 已写入内核充电阈值 20%–80%，由内核自动停止/恢复充电", " · kernel charge thresholds 20%–80% written; the kernel stops and resumes charging automatically");
                }
                String nodeInfo = Lang.t("（节点 " + nd + "）", " (node " + nd + ")");
                if (!chOn) {
                    return lvText + Lang.t(" · 充电已暂停：到 80% 自动停止，降到 20% 自动恢复", " · charging paused: stops at 80%, resumes at 20%") + nodeInfo;
                }
                if (lv >= 0 && lv <= ChargeLogic.RESUME_LEVEL) {
                    return lvText + Lang.t(" · 已恢复充电（电量 ≤ 20%），到 80% 自动停止", " · charging resumed (battery ≤ 20%); stops at 80%") + nodeInfo;
                }
                return lvText + Lang.t(" · 正在充电：到 80% 自动停止，降到 20% 自动恢复", " · charging: stops at 80%, resumes at 20%") + nodeInfo;
            default:
                return lvText;
        }
    }

    // ======================================================================
    // Root execution
    // ======================================================================
    private static class SuResult {
        boolean ok;
        String output = "";
    }

    private static SuResult runSu(String script) {
        SuResult res = new SuResult();
        Process proc = null;
        for (String su : SU_CANDIDATES) {
            try {
                proc = new ProcessBuilder(su, "-c", script).redirectErrorStream(true).start();
                break;
            } catch (Exception e) {
                proc = null;
            }
        }
        if (proc == null) return res;

        final Process p = proc;
        Thread killer = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(SU_TIMEOUT_MS);
                } catch (InterruptedException e) {
                    return;
                }
                try {
                    p.destroy();
                } catch (Exception ignored) {
                }
            }
        });
        killer.setDaemon(true);
        killer.start();
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            int code = p.waitFor();
            res.output = sb.toString();
            res.ok = code == 0;
        } catch (Exception ignored) {
        } finally {
            killer.interrupt();
            try {
                p.destroy();
            } catch (Exception ignored) {
            }
        }
        return res;
    }

    // ======================================================================
    // Watchdog alarm + background checks (also used by receivers)
    // ======================================================================
    private static int piFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }

    private static PendingIntent watchdogIntent(Context ctx) {
        Intent i = new Intent(ctx, ChargeReceiver.class).setAction(ACTION_WATCHDOG);
        return PendingIntent.getBroadcast(ctx, REQ_WATCHDOG, i, piFlags());
    }

    /** Arms (or cancels, when the feature is off) the 15-minute safety-net check. */
    public static void scheduleWatchdog(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = watchdogIntent(ctx);
            Prefs p = new Prefs(ctx);
            if (!p.isChargeLimitEnabled()) {
                am.cancel(pi);
                return;
            }
            long at = System.currentTimeMillis() + WATCHDOG_INTERVAL_MS;
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * One-shot background evaluation for broadcasts (power connected, battery low, watchdog, boot).
     * Runs on its own short-lived thread and re-arms the watchdog afterwards.
     */
    public static void backgroundCheck(final Context context) {
        final Context app = context.getApplicationContext();
        if (!new Prefs(app).isChargeLimitEnabled()) {
            scheduleWatchdog(app);
            return;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Prefs prefs = new Prefs(app);
                    if (!prefs.isChargeLimitEnabled()) return;
                    SuResult r = runSu(ChargeLogic.probeScript(ChargeLogic.DEFAULT_DIR));
                    ChargeLogic.Probe p = ChargeLogic.parseProbe(r.output);
                    if (!p.isReady()) return;
                    if (!prefs.isChargeLimitEnabled()) return;
                    if (p.strategy == ChargeLogic.STRAT_THRESHOLDS) {
                        runSu(ChargeLogic.thresholdScript(ChargeLogic.DEFAULT_DIR, true));
                    } else {
                        int level = readBatteryLevel(app);
                        int d = ChargeLogic.decisionForLevel(level, p.strategy, p.chargingOn);
                        if (d == 0) {
                            runSu(ChargeLogic.boolWriteScript(ChargeLogic.DEFAULT_DIR, p.node, false, p.inverted));
                        } else if (d == 1) {
                            runSu(ChargeLogic.boolWriteScript(ChargeLogic.DEFAULT_DIR, p.node, true, p.inverted));
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    scheduleWatchdog(app);
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }
}
