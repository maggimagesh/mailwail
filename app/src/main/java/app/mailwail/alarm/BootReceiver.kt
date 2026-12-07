package app.mailwail.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A phone restart (or a MailWail update) wipes the alarm Android was holding
 * for a snooze. This sets it again. Only Android itself can send these two
 * broadcasts, and the receiver does nothing with any other.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> AlarmController.restoreSnooze(context)
        }
    }
}
