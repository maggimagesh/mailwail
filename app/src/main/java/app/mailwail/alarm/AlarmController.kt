package app.mailwail.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import app.mailwail.MainActivity
import app.mailwail.core.DisplayText
import app.mailwail.data.Repository
import app.mailwail.data.TestStage
import java.util.concurrent.Executors

/** Starts, snoozes and stops the alarm. */
object AlarmController {
    private const val REQ_RING = 100
    private const val REQ_SHOW = 101
    private val background = Executors.newSingleThreadExecutor { r -> Thread(r, "mailwail-alarm") }

    /** A matching Gmail alert arrived. Called on a background thread. */
    fun ringForMail(context: Context, ruleName: String, subject: String, sender: String) {
        val repo = Repository.get(context)
        val now = System.currentTimeMillis()
        if (repo.mailTest.value.stage == TestStage.WAITING) repo.markMailTestPassed(now)
        start(context, record(context, now, ruleName, subject, sender, isTest = false))
    }

    /** The "Test alarm" button. */
    fun ringTest(context: Context) {
        val app = context.applicationContext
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
        AlarmState.ringing(ringing)
        try {
            ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, ringing))
        } catch (_: RuntimeException) {
            // Android can refuse to start the sound from the background. An exact
            // alarm one second from now is always allowed to start it.
            scheduleAt(context, System.currentTimeMillis() + 1_000L, ringing)
        }
    }

    fun stop(context: Context) {
        cancelScheduled(context)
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
