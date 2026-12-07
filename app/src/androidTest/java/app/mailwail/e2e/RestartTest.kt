package app.mailwail.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mailwail.alarm.AlarmController
import app.mailwail.alarm.AlarmState
import app.mailwail.alarm.SnoozeStore
import app.mailwail.e2e.Phone.bookingSubject
import app.mailwail.e2e.Phone.gmail
import app.mailwail.e2e.Phone.waitForRinging
import app.mailwail.e2e.Phone.waitUntil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A snooze survives the phone restarting. The script runs [beforeRestart],
 * reboots the emulator, checks Android's alarm list from the shell, then runs
 * [afterRestart].
 */
@RunWith(AndroidJUnit4::class)
class RestartTest {
    private val saved get() = File(Phone.ctx.filesDir, "restart-test.txt")

    @Test
    fun beforeRestart() {
        Phone.reset()
        Phone.repo.updateSettings { it.copy(snoozeMinutes = 10) }
        val subject = bookingSubject("restart")
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        Phone.inst.runOnMainSync { AlarmController.snooze(Phone.ctx) }
        waitUntil("the snooze") { AlarmState.snoozedUntil.value > 0L && SnoozeStore.load(Phone.ctx) != null }
        val snooze = SnoozeStore.load(Phone.ctx)!!
        saved.writeText("${snooze.atMillis}\n$subject\n")
    }

    @Test
    fun afterRestart() {
        val (at, subject) = saved.readLines().let { it[0].toLong() to it[1] }
        val snooze = SnoozeStore.load(Phone.ctx)
        assertNotNull("The snooze is still saved after the restart", snooze)
        assertEquals(subject, snooze!!.ringing.subject)
        assertTrue("Same ring-again time (or a few seconds later if it was due)", snooze.atMillis >= at)
        assertNotNull("Android holds the ring-again alarm again", Phone.scheduledRing())
        assertNotNull("The snooze notification is back", Phone.snoozedNotification())
        assertEquals(snooze.atMillis, AlarmState.snoozedUntil.value)

        // It still rings: bring the time forward by ringing the saved snooze now.
        AlarmController.scheduleAt(Phone.ctx, System.currentTimeMillis() + 2_000L, snooze.ringing)
        waitForRinging(subject, timeoutMs = 30_000)
        Phone.reset()
        saved.delete()
    }
}
