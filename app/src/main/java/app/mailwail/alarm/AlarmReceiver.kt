package app.mailwail.alarm

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.mailwail.data.Outcome
import app.mailwail.data.Repository

/** Private receiver: a snooze ending, or Stop pressed on a snoozed alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_RING -> {
                val ringing = Ringing.from(intent) ?: return
                AlarmState.ringing(ringing)
                try {
                    ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, ringing))
                } catch (_: RuntimeException) {
                    AlarmState.clear()
                }
            }
            ACTION_CANCEL_SNOOZE -> {
                AlarmController.cancelScheduled(context)
                context.getSystemService(NotificationManager::class.java)?.cancel(AlarmService.NOTIFICATION_SNOOZED)
                Ringing.from(intent)?.let { Repository.get(context).setOutcome(it.historyId, Outcome.STOPPED) }
                AlarmState.clear()
            }
        }
    }

    companion object {
        const val ACTION_RING = "app.mailwail.action.RING"
        const val ACTION_CANCEL_SNOOZE = "app.mailwail.action.CANCEL_SNOOZE"
    }
}
