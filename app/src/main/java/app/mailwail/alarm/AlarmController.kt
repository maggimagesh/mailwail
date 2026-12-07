package app.mailwail.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.mailwail.MailWailApp
import app.mailwail.MainActivity
import app.mailwail.R
import app.mailwail.core.DisplayText
import app.mailwail.data.Outcome
import app.mailwail.data.Repository
import app.mailwail.data.TestStage
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

/** Starts, snoozes and stops the alarm. */
object AlarmController {
    private const val REQ_RING = 100
    private const val REQ_SHOW = 101
    private const val REQ_CANCEL_SNOOZE = 3

    /** A snooze missed while the phone was off this long is dropped instead of ringing late. */
    internal const val STALE_SNOOZE_MILLIS = 12 * 60 * 60_000L
    private val background = Executors.newSingleThreadExecutor { r -> Thread(r, "mailwail-alarm") }

    /** A matching Gmail alert arrived. Called on a background thread. */
    fun ringForMail(context: Context, ruleName: String, subject: String, sender: String) {
        val repo = Repository.get(context)
        val now = System.currentTimeMillis()
        if (repo.mailTest.value.stage == TestStage.WAITING) repo.markMailTestPassed(now)
        start(context, record(context, now, ruleName, subject, sender, isTest = false))
    }

    /** The "Test alarm" button. Called on the main thread. */
    fun ringTest(context: Context) {
        val app = context.applicationContext
        if (PhoneSound.plan(app, Repository.get(app).settings.value).isQuiet) {
            Toast.makeText(
                context,
                "Your phone is on silent or Do Not Disturb, so the test stays quiet and only shows a notification.",
                Toast.LENGTH_LONG,
            ).show()
        }
        background.execute {
            start(app, record(app, System.currentTimeMillis(), "Test alarm", "This is how MailWail sounds", "MailWail", isTest = true))
        }
    }

    private fun record(context: Context, now: Long, ruleName: String, subject: String, sender: String, isTest: Boolean): Ringing {
        val id = Repository.get(context).recordAlarm(now, ruleName, subject, sender, isTest)
        return Ringing(
            historyId = id,
            ruleName = DisplayText.clean(ruleName, 40),
            subject = DisplayText.clean(subject, 160),
            sender = DisplayText.clean(sender, 60),
            startedAt = now,
            isTest = isTest,
        )
    }

    fun start(context: Context, ringing: Ringing) {
        try {
            ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, ringing))
        } catch (_: RuntimeException) {
            // Android can refuse to start the sound from the background. An exact
            // alarm one second from now is always allowed to start it.
            scheduleAt(context, System.currentTimeMillis() + 1_000L, ringing)
        }
    }

    /** Stop from any screen: ends the ringing alarm and any snoozed one. */
    fun stop(context: Context) {
        cancelSnooze(context, fallback = null)
        try {
            context.startService(AlarmService.stopIntent(context))
        } catch (_: RuntimeException) {
            AlarmState.clear()
        }
    }

    fun snooze(context: Context) {
        try {
            context.startService(AlarmService.snoozeIntent(context))
        } catch (_: RuntimeException) {
            AlarmState.clear()
        }
    }

    /**
     * Ends a snoozed alarm: cancels its scheduled ring, removes its notification
     * and marks it stopped in the history.
     * @param fallback the alarm named by an older snooze notification, used when nothing was saved
     */
    fun cancelSnooze(context: Context, fallback: Ringing?) {
        cancelScheduled(context)
        context.getSystemService(NotificationManager::class.java)?.cancel(AlarmService.NOTIFICATION_SNOOZED)
        val snoozed = SnoozeStore.load(context)?.ringing ?: fallback
        SnoozeStore.clear(context)
        if (snoozed != null) Repository.get(context).setOutcome(snoozed.historyId, Outcome.STOPPED)
        AlarmState.clearSnooze()
    }

    /** After a restart or an update: sets the saved snooze again, or drops it if it is many hours old. */
    fun restoreSnooze(context: Context) {
        val s = SnoozeStore.load(context) ?: return
        val now = System.currentTimeMillis()
        if (now - s.atMillis > STALE_SNOOZE_MILLIS) {
            SnoozeStore.clear(context)
            Repository.get(context).setOutcome(s.ringing.historyId, Outcome.MISSED)
            return
        }
        val at = maxOf(s.atMillis, now + 5_000L)
        SnoozeStore.save(context, at, s.ringing)
        scheduleAt(context, at, s.ringing)
        AlarmState.snoozed(at)
        showSnoozedNotice(context, s.ringing, at)
    }

    /** The app started: show a saved snooze on the home screen. */
    fun loadSnoozeState(context: Context) {
        val s = SnoozeStore.load(context) ?: return
        if (s.atMillis > System.currentTimeMillis() && AlarmState.ringing.value == null) AlarmState.snoozed(s.atMillis)
    }

    fun showSnoozedNotice(context: Context, r: Ringing, at: Long) {
        val cancel = PendingIntent.getBroadcast(
            context, REQ_CANCEL_SNOOZE,
            r.putInto(Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_CANCEL_SNOOZE)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
        val n = NotificationCompat.Builder(context, MailWailApp.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_mailwail)
            .setContentTitle("Snoozed until $time")
            .setContentText(r.ruleName)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Stop alarm", cancel)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(AlarmService.NOTIFICATION_SNOOZED, n)
        } catch (_: SecurityException) {
        }
    }

    fun scheduleAt(context: Context, atMillis: Long, ringing: Ringing) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val ring = ringPendingIntent(context, ringing)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (canExact) {
                val show = PendingIntent.getActivity(
                    context, REQ_SHOW, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), ring)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, ring)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, ring)
        }
    }

    fun cancelScheduled(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, REQ_RING, Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RING),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    private fun ringPendingIntent(context: Context, ringing: Ringing): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQ_RING,
            ringing.putInto(Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RING)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
