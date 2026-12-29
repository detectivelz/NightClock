package com.nightclock.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Safety-net receiver for the charging limiter: 15-minute watchdog, charger plugged/unplugged and low battery.
 */
public class ChargeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        Prefs p = new Prefs(app);
        if (!p.isChargeLimitEnabled()) {
            ChargingController.scheduleWatchdog(app);
            return;
        }
        ChargingController.backgroundCheck(app);
        ChargingController.scheduleWatchdog(app);
    }
}
