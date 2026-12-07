package app.mailwail

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.mailwail.data.Repository

class MailWailApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createChannels()
        Repository.get(this)
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val alarm = NotificationChannel(CHANNEL_ALARM, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "The ringing alarm and its Stop button"
            setSound(null, null) // MailWail plays the alarm sound itself, on the alarm volume
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        val status = NotificationChannel(CHANNEL_STATUS, "Snooze", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows when a snoozed alarm will ring again"
            setSound(null, null)
        }
        nm.createNotificationChannels(listOf(alarm, status))
    }

    companion object {
        const val CHANNEL_ALARM = "alarm"
        const val CHANNEL_STATUS = "status"
    }
}
