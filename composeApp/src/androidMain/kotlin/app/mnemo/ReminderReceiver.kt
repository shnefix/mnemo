package app.mnemo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mnemo.domain.reminder.Reminder
import app.mnemo.platform.ReminderScheduler
import app.mnemo.platform.appContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fires once a day at the chosen hour: counts what is due and posts
 * "You have N cards due" (nothing when N is 0), then arms the next day.
 * Also re-arms after a reboot, since alarms do not survive one.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        appContext = context.applicationContext
        val hours = Reminder.hours().ifEmpty { return }
        if (intent.action != ACTION_REMIND) {
            ReminderScheduler.sync(hours)
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val graph = GraphHolder.get(appContext)
                val due = Reminder.dueTotal(graph)
                if (due > 0) {
                    val (streak, reviewedToday) = Reminder.streakInfo(graph)
                    ReminderScheduler.notify(appContext, Reminder.messageInMode(due, streak, reviewedToday))
                }
                DueWidget.updateAll(appContext)
                // Days the app is not opened still get their backup.
                runCatching {
                    app.mnemo.data.io.AutoBackup
                        .runIfDue(graph)
                }
            } catch (_: Exception) {
                // A failed count must not stop tomorrow's reminder.
            } finally {
                ReminderScheduler.sync(hours)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "app.mnemo.action.REMIND"
    }
}
