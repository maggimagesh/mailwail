package app.mailwail

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import app.mailwail.alarm.AlarmController
import app.mailwail.alarm.AlarmService
import app.mailwail.alarm.AlarmState
import app.mailwail.alarm.BootReceiver
import app.mailwail.alarm.PhoneSound
import app.mailwail.alarm.Ringing
import app.mailwail.alarm.SnoozeStore
import app.mailwail.data.Outcome
import app.mailwail.data.Repository
import app.mailwail.listen.MailAlertListener
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Snooze, Stop, restart and silent-mode behaviour of the alarm. */
@RunWith(RobolectricTestRunner::class)
class AlarmFlowTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val repo = Repository.forTest(app)
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val am = app.getSystemService(AlarmManager::class.java)

    @Before fun clean() {
        SnoozeStore.clear(app)
        AlarmState.clear()
    }

    @After fun tidy() {
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        SnoozeStore.clear(app)
        AlarmState.clear()
    }

    private fun alarm(subject: String = "Example booking open"): Ringing {
        val now = System.currentTimeMillis()
        val id = repo.recordAlarm(now, "Example booking", subject, "Venue A", false)
        return Ringing(id, "Example booking", subject, "Venue A", now, false)
    }

    private fun outcomeOf(id: Long): Outcome? {
        val until = System.currentTimeMillis() + 3_000
        while (System.currentTimeMillis() < until) {
            val o = repo.history.value.firstOrNull { it.id == id }?.outcome
            if (o != null && o != Outcome.RINGING) return o
            Thread.sleep(20)
        }
        return repo.history.value.firstOrNull { it.id == id }?.outcome
    }

    private fun snoozeNotice(): Notification? = shadowOf(nm).getNotification(AlarmService.NOTIFICATION_SNOOZED)

    @Test fun snoozeIsSavedAndReadBack() {
        val r = alarm()
        SnoozeStore.save(app, 123_456L, r)
        val s = assertNotNull(SnoozeStore.load(app))
        assertEquals(123_456L, s.atMillis)
        assertEquals(r, s.ringing)
        SnoozeStore.clear(app)
        assertNull(SnoozeStore.load(app))
    }

    @Test fun restartSetsTheSnoozeAgain() {
        val r = alarm()
        val at = System.currentTimeMillis() + 10 * 60_000L
        SnoozeStore.save(app, at, r)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        val next = assertNotNull(shadowOf(am).nextScheduledAlarm, "the snooze is scheduled again")
        assertEquals(at, next.triggerAtMs)
        assertEquals(at, AlarmState.snoozedUntil.value)
        assertNotNull(snoozeNotice(), "the snooze notification is back")
    }

    @Test fun aSnoozeThatEndedWhileThePhoneWasOffRingsSoon() {
        val r = alarm()
        SnoozeStore.save(app, System.currentTimeMillis() - 60_000L, r)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        val next = assertNotNull(shadowOf(am).nextScheduledAlarm)
        assertTrue(next.triggerAtMs > System.currentTimeMillis())
        assertTrue(next.triggerAtMs < System.currentTimeMillis() + 60_000L)
    }

    @Test fun aVeryOldSnoozeIsDroppedAsMissed() {
        val r = alarm()
        SnoozeStore.save(app, System.currentTimeMillis() - AlarmController.STALE_SNOOZE_MILLIS - 60_000L, r)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull(shadowOf(am).nextScheduledAlarm)
        assertNull(SnoozeStore.load(app))
        assertEquals(Outcome.MISSED, outcomeOf(r.historyId))
    }

    @Test fun restartReceiverIgnoresOtherBroadcasts() {
        SnoozeStore.save(app, System.currentTimeMillis() + 60_000L, alarm())
        for (action in listOf("app.mailwail.action.RING", Intent.ACTION_TIME_CHANGED, "com.evil.BOOT")) {
            BootReceiver().onReceive(app, Intent(action))
        }
        BootReceiver().onReceive(app, null)
        assertNull(shadowOf(am).nextScheduledAlarm)
    }

    @Test fun stopOnTheHomeScreenEndsASnoozedAlarm() {
        val r = alarm()
        val at = System.currentTimeMillis() + 5 * 60_000L
        SnoozeStore.save(app, at, r)
        AlarmController.scheduleAt(app, at, r)
        AlarmController.showSnoozedNotice(app, r, at)
        AlarmState.snoozed(at)

        AlarmController.stop(app)

        assertNull(shadowOf(am).nextScheduledAlarm, "the snooze will not ring")
        assertNull(snoozeNotice(), "the snooze notification is gone")
        assertNull(SnoozeStore.load(app))
        assertEquals(0L, AlarmState.snoozedUntil.value)
        assertEquals(Outcome.STOPPED, outcomeOf(r.historyId))
    }

    @Test fun stopOnTheSnoozeNotificationWorksForAnOlderSnooze() {
        // A snooze set by 2.0.1 was not saved; the notification still names it.
        val r = alarm()
        AlarmController.cancelSnooze(app, fallback = r)
        assertEquals(Outcome.STOPPED, outcomeOf(r.historyId))
    }

    @Test fun silentPhoneMeansAQuietAlert() {
        val audio = app.getSystemService(AudioManager::class.java)
        val s = repo.settings.value.copy(ringOnSilent = false, vibrate = true)
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertTrue(PhoneSound.plan(app, s).isQuiet)
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertFalse(PhoneSound.plan(app, s).isQuiet)
        assertTrue(PhoneSound.plan(app, s.copy(vibrate = false)).isQuiet)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertFalse(PhoneSound.plan(app, s).isQuiet)
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertFalse(PhoneSound.plan(app, s.copy(ringOnSilent = true)).isQuiet)
    }

    @Test fun doNotDisturbMeansAQuietAlert() {
        val s = repo.settings.value.copy(ringOnSilent = false)
        app.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_NORMAL
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertTrue(PhoneSound.plan(app, s).isQuiet)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        assertFalse(PhoneSound.plan(app, s).isQuiet)
    }

    @Test fun reconnectingTheListenerNeverCrashes() {
        MailAlertListener.reconnect(app)
        assertFalse(MailAlertListener.connected.value)
    }
}
