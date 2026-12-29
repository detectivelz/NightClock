package com.nightclock.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/**
 * Computes the display window (may cross midnight) and schedules exact transition alarms
 * so the clock wakes up by itself when the window starts.
 */
public final class ScheduleManager {
    public static final String ACTION_BOUNDARY = "com.nightclock.app.action.SCHEDULE_BOUNDARY";
    private static final int REQ_OPERATION = 1001;
    private static final int REQ_SHOW = 1002;

    private ScheduleManager() {
    }

    /** True when no window restriction applies (schedule off, or start == end meaning all day). */
    public static boolean isAlwaysOn(Prefs p) {
        return !p.isScheduleEnabled() || p.getStartMinute() == p.getEndMinute();
    }

    /** Whether minute-of-day nowMin lies inside [startMin, endMin), handling windows that cross midnight. */
    public static boolean isInWindow(int startMin, int endMin, int nowMinute) {
        if (startMin == endMin) return true;
        if (startMin < endMin) return nowMinute >= startMin && nowMinute < endMin;
        return nowMinute >= startMin || nowMinute < endMin;
    }

    /** Next time (strictly after now) at which the window state changes. */
    public static long nextBoundaryMillis(int startMin, int endMin, long nowMillis) {
        long best = Long.MAX_VALUE;
        int[] minutes = new int[]{startMin, endMin};
        for (int dayOffset = 0; dayOffset <= 1; dayOffset++) {
            for (int m : minutes) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(nowMillis);
                c.add(Calendar.DAY_OF_YEAR, dayOffset);
                c.set(Calendar.HOUR_OF_DAY, m / 60);
                c.set(Calendar.MINUTE, m % 60);
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                long t = c.getTimeInMillis();
                if (t > nowMillis + 50L && t < best) best = t;
            }
        }
        if (best == Long.MAX_VALUE) best = nowMillis + 24L * 60L * 60L * 1000L;
        return best;
    }

    private static int piFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }

    public static PendingIntent boundaryOperation(Context ctx) {
        Intent i = new Intent(ctx, ScheduleReceiver.class).setAction(ACTION_BOUNDARY);
        return PendingIntent.getBroadcast(ctx, REQ_OPERATION, i, piFlags());
    }

    public static boolean canScheduleExact(Context ctx) {
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        }
        return true;
    }

    /**
     * (Re)arms the alarm for the next window boundary. Returns the trigger time, or -1 when no alarm is needed.
     */
    public static long reschedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return -1L;
        PendingIntent op = boundaryOperation(ctx);
        Prefs p = new Prefs(ctx);
        if (isAlwaysOn(p)) {
            am.cancel(op);
            return -1L;
        }
        long now = System.currentTimeMillis();
        long trigger = nextBoundaryMillis(p.getStartMinute(), p.getEndMinute(), now);
        boolean exact = canScheduleExact(ctx);
        try {
            if (exact && Build.VERSION.SDK_INT >= 21) {
                // setAlarmClock is exact, survives Doze and lets the app bring the clock to front.
                PendingIntent show = PendingIntent.getActivity(ctx, REQ_SHOW,
                        ClockActivity.intentFor(ctx, true), piFlags());
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(trigger, show), op);
            } else if (exact) {
                am.setExact(AlarmManager.RTC_WAKEUP, trigger, op);
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, op);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, trigger, op);
            }
        } catch (SecurityException e) {
            // Exact alarm permission revoked between check and call: fall back to an inexact alarm.
            try {
                if (Build.VERSION.SDK_INT >= 23) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, op);
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, trigger, op);
                }
            } catch (Exception ignored) {
            }
        } catch (Exception ignored) {
        }
        return trigger;
    }
}
