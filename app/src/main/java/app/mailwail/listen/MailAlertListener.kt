package app.mailwail.listen

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.mailwail.alarm.AlarmController
import app.mailwail.core.Decision
import app.mailwail.core.NotificationFields
import app.mailwail.core.SourceFilter
import app.mailwail.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Android shows MailWail each new notification. MailWail reads only those
 * from Gmail (checked by exact package name), keeps nothing from the rest,
 * and never sends anything anywhere.
 */
class MailAlertListener : NotificationListenerService() {
    private var worker: ExecutorService? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        _connected.value = true
        if (worker == null) worker = Executors.newSingleThreadExecutor { r -> Thread(r, "mailwail-listen") }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _connected.value = false
        worker?.shutdown()
        worker = null
        // Some phones cut the link to save battery. Ask Android to connect MailWail again.
        reconnect(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        if (!SourceFilter.isMailApp(n.packageName)) return // other apps: not even read
        val fields = NotificationText.from(n.packageName, n.notification) ?: return
        val w = worker ?: Executors.newSingleThreadExecutor().also { worker = it }
        try {
            w.execute { handle(fields) }
        } catch (_: RuntimeException) {
            handle(fields)
        }
    }

    private fun handle(fields: NotificationFields) {
        val repo = Repository.get(applicationContext)
        val now = System.currentTimeMillis()
        val decision = repo.decider.decide(fields, repo.loadRules(), repo.settings.value.armed, now)
        when (decision) {
            is Decision.Ring -> {
                repo.noteMailAlertSeen(now, matched = true)
                AlarmController.ringForMail(applicationContext, decision.rule.name, decision.alert.subject, decision.alert.sender)
            }
            is Decision.Ignored -> when (decision.reason) {
                Decision.Reason.NO_MATCH -> repo.noteMailAlertSeen(now, matched = false)
                Decision.Reason.DUPLICATE, Decision.Reason.PAUSED -> repo.noteMailAlertSeen(now, matched = true)
                Decision.Reason.NO_TEXT, Decision.Reason.NOT_MAIL_APP -> Unit
            }
        }
    }

    override fun onDestroy() {
        _connected.value = false
        worker?.shutdown()
        worker = null
        super.onDestroy()
    }

    companion object {
        private val _connected = MutableStateFlow(false)

        /** True while Android is passing Gmail alerts to MailWail. */
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        /** Asks Android to connect MailWail's listener again. Does nothing if access is off. */
        fun reconnect(context: Context) {
            try {
                requestRebind(ComponentName(context.applicationContext, MailAlertListener::class.java))
            } catch (_: RuntimeException) {
                // Access is off or the phone refused; the home screen shows the way to fix it.
            }
        }
    }
}
