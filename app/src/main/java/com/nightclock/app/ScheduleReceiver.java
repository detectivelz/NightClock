package com.nightclock.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/**
 * Fired at the start/end of the configured display window.
 * Arms the alarm for the following boundary and, if a window just started, wakes the clock.
 */
public class ScheduleReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Prefs p = new Prefs(context);
        boolean active = ScheduleManager.isAlwaysOn(p);
        if (!active) {
            Calendar now = Calendar.getInstance();
            int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            active = ScheduleManager.isInWindow(p.getStartMinute(), p.getEndMinute(), nowMin);
        }
        // Arm the next boundary first so a failure below can never stop future wake-ups.
        ScheduleManager.reschedule(context);

        if (active && p.isScheduleEnabled()) {
            try {
                Intent launch = ClockActivity.intentFor(context, true);
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(launch);
            } catch (Exception ignored) {
                // Background launch blocked by the OS (e.g. battery settings) - the user can open the app manually.
            }
        }
    }
}
