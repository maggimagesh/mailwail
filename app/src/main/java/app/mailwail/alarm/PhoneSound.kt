package app.mailwail.alarm

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import app.mailwail.core.PhoneMode
import app.mailwail.core.SoundPlan
import app.mailwail.core.SoundPolicy
import app.mailwail.data.AppSettings

/** Reads the phone's sound mode and Do Not Disturb, then asks [SoundPolicy] what an alarm may do. */
object PhoneSound {
    fun plan(context: Context, s: AppSettings): SoundPlan {
        val mode = when (context.getSystemService(AudioManager::class.java)?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> PhoneMode.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> PhoneMode.VIBRATE
            else -> PhoneMode.NORMAL
        }
        val filter = context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
        val dndOn = filter != null && filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        return SoundPolicy.plan(s.ringOnSilent, mode, dndOn, s.vibrate)
    }
}
