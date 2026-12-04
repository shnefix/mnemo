package app.mnemo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mnemo.domain.reminder.Reminder
import app.mnemo.platform.ReminderScheduler
import app.mnemo.platform.appContext

/**
 * Re-arms the daily reminder after a reboot (alarms don't survive one) or an app update.
 * The only receiver other apps can reach, and all it does is schedule: the reminder itself
 * ([ReminderReceiver]) is private to Mnemo, so no other app can make it post notifications.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        appContext = context.applicationContext
        val hours = Reminder.hours().ifEmpty { return }
        ReminderScheduler.sync(hours)
    }
}
