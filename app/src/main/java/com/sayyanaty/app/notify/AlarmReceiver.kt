package com.sayyanaty.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_ODO) {
            Reminders.notifyOdometer(context)
            Reminders.afterOdometerFired(context)
            return
        }
        // BOOT_COMPLETED / MY_PACKAGE_REPLACED / TIME_SET / TIMEZONE_CHANGED: أندرويد بيلغي الألارم، فبنرجّعها.
        Reminders.schedule(context)
        Reminders.restoreOdometer(context)
        Reminders.checkAndNotify(context)
    }
}
