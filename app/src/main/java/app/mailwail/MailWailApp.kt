package app.mailwail

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.mailwail.alarm.AlarmController
import app.mailwail.data.Repository

class MailWailApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createChannels()
        Repository.get(this)
        AlarmController.loadSnoozeState(this)
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val alarm = NotificationChannel(CHANNEL_ALARM, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "The ringing alarm and its Stop button"
            setSound(null, null) // MailWail plays the sound itself, at the phone's own volume
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        val status = NotificationChannel(CHANNEL_STATUS, "Snooze", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows when a snoozed alarm will ring again"
            setSound(null, null)
        }
        val quiet = NotificationChannel(CHANNEL_QUIET, "Quiet alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A matching mail while your phone is on silent or Do Not Disturb"
            setSound(null, null) // never makes a sound
            enableVibration(false)
        }
        nm.createNotificationChannels(listOf(alarm, status, quiet))
    }

    companion object {
        const val CHANNEL_ALARM = "alarm"
        const val CHANNEL_STATUS = "status"
        const val CHANNEL_QUIET = "quiet"
    }
}
