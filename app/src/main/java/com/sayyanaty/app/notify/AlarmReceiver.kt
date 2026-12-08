package com.sayyanaty.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_ODO_CAR) {
            val carId = intent.getLongExtra("carId", 0L)
            if (carId > 0L) {
                Reminders.notifyOdometer(context, carId)
                Reminders.afterOdometerFired(context, carId)
            }
            return
        }
        // BOOT_COMPLETED / MY_PACKAGE_REPLACED / TIME_SET / TIMEZONE_CHANGED: أندرويد بيلغي الألارم، فبنرجّعها.
        Reminders.ensureChannel(context)
        Reminders.schedule(context)
        Reminders.restoreOdometer(context)
        Reminders.checkAndNotify(context)
    }
}
