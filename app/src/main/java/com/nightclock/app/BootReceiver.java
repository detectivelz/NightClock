package com.nightclock.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/**
 * Re-arms the schedule after boot, app update, or clock/timezone changes, and (on devices that allow it)
 * brings the clock to the front right after boot.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Prefs p = new Prefs(context);
        ScheduleManager.reschedule(context);

        // Charging limiter: after a reboot the kernel switch is back to "charging", so re-apply the limit if enabled.
        ChargingController.scheduleWatchdog(context);
        if (p.isChargeLimitEnabled()) {
            ChargingController.backgroundCheck(context);
        }

        boolean active;
        if (ScheduleManager.isAlwaysOn(p)) {
            active = true;
        } else {
            Calendar now = Calendar.getInstance();
            int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            active = ScheduleManager.isInWindow(p.getStartMinute(), p.getEndMinute(), nowMin);
        }
        if (!active) return;

        String action = intent != null ? intent.getAction() : null;
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || "com.htc.intent.action.QUICKBOOT_POWERON".equals(action);
        if (!boot) return;
        try {
            Intent launch = ClockActivity.intentFor(context, true);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(launch);
        } catch (Exception ignored) {
            // Blocked on newer Android unless the app is the default home; harmless.
        }
    }
}
