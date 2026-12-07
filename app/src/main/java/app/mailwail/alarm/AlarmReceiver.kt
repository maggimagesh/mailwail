package app.mailwail.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Private receiver: a snooze ending, or Stop pressed on a snoozed alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_RING -> {
                val ringing = Ringing.from(intent) ?: return
                try {
                    ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, ringing))
                } catch (_: RuntimeException) {
                    AlarmState.clearSnooze()
                }
            }
            ACTION_CANCEL_SNOOZE -> AlarmController.cancelSnooze(context, fallback = Ringing.from(intent))
        }
    }

    companion object {
        const val ACTION_RING = "app.mailwail.action.RING"
        const val ACTION_CANCEL_SNOOZE = "app.mailwail.action.CANCEL_SNOOZE"
    }
}
