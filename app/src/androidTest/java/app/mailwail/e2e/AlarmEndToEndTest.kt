package app.mailwail.e2e

import android.media.AudioManager
import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import app.mailwail.alarm.AlarmState
import app.mailwail.alarm.SnoozeStore
import app.mailwail.data.Outcome
import app.mailwail.e2e.Phone.anyAlarmSound
import app.mailwail.e2e.Phone.alarmSoundPlaying
import app.mailwail.e2e.Phone.audio
import app.mailwail.e2e.Phone.bookingSubject
import app.mailwail.e2e.Phone.device
import app.mailwail.e2e.Phone.gmail
import app.mailwail.e2e.Phone.ringtonePlaying
import app.mailwail.e2e.Phone.waitForRinging
import app.mailwail.e2e.Phone.waitUntil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real path on a real Android 15 phone (the emulator): a Gmail
 * notification reaches MailWail's notification listener, the alarm rings at
 * the phone's own volume, and Stop, Snooze and the volume buttons work.
 */
@RunWith(AndroidJUnit4::class)
class AlarmEndToEndTest {
    @Before fun setUp() = Phone.reset()
    @After fun tearDown() = Phone.reset()

    @Test
    fun matchingGmailRingsOnTheRingVolumeAndNeverChangesIt() {
        val ringBefore = audio.getStreamVolume(AudioManager.STREAM_RING)
        val alarmBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val subject = bookingSubject("Doomsday")

        gmail("Ticket desk", subject, "Seats are now available")

        waitForRinging(subject)
        waitUntil("the ringtone to play") { ringtonePlaying() }
        assertFalse("It must not use the Alarm volume when 'Ring even on silent' is off", alarmSoundPlaying())
        assertNotNull("The alarm notification with Stop shows", Phone.ringingNotification())
        assertEquals("Ring volume untouched", ringBefore, audio.getStreamVolume(AudioManager.STREAM_RING))
        assertEquals("Alarm volume untouched", alarmBefore, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        Phone.waitForHistory(subject) { it.outcome == Outcome.RINGING && it.sender == "Ticket desk" && !it.isTest }
    }

    @Test
    fun followsALowRingVolume() {
        audio.setStreamVolume(AudioManager.STREAM_RING, 1, 0)
        val subject = bookingSubject("low volume")

        gmail("Ticket desk", subject)

        waitForRinging(subject)
        waitUntil("the ringtone to play") { ringtonePlaying() }
        assertEquals("MailWail must not turn the Ring volume up", 1, audio.getStreamVolume(AudioManager.STREAM_RING))
    }

    @Test
    fun mailThatFitsNoRuleStaysQuiet() {
        gmail("Newsletter", "Weekly digest ${System.nanoTime()}")
        Phone.staysTrue("no alarm for a mail that fits no rule", 6_000) { AlarmState.ringing.value == null && !anyAlarmSound() }
    }

    @Test
    fun pausedMailWailStaysQuiet() {
        Phone.repo.updateSettings { it.copy(armed = false) }
        gmail("Ticket desk", bookingSubject("paused"))
        Phone.staysTrue("no alarm while paused", 6_000) { AlarmState.ringing.value == null && !anyAlarmSound() }
    }

    @Test
    fun sameMailTwiceRingsOnce() {
        val subject = bookingSubject("twice")
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        Phone.inst.runOnMainSync { app.mailwail.alarm.AlarmController.stop(Phone.ctx) }
        waitUntil("the alarm to stop") { AlarmState.ringing.value == null && !anyAlarmSound() }

        gmail("Ticket desk", subject) // Gmail updating the same alert
        Phone.staysTrue("no second alarm for the same mail", 6_000) { AlarmState.ringing.value == null }
    }

    @Test
    fun stopButtonOnTheNotificationEndsTheAlarm() {
        val subject = bookingSubject("notification stop")
        gmail("Ticket desk", subject)
        waitForRinging(subject)

        device.openNotification()
        val stop = device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("stop", java.util.regex.Pattern.CASE_INSENSITIVE))), 5_000)
            ?: run {
                // The alarm notification may show collapsed: expand it to reach its buttons.
                device.wait(Until.findObject(By.textStartsWith("Booking open!")), 5_000)?.swipe(androidx.test.uiautomator.Direction.DOWN, 1f)
                device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("stop", java.util.regex.Pattern.CASE_INSENSITIVE))), 5_000)
            }
        assertNotNull("Stop button on the alarm notification", stop)
        stop!!.click()

        waitUntil("the alarm to stop") { AlarmState.ringing.value == null && !anyAlarmSound() }
        assertNull(Phone.ringingNotification())
        assertNull("Stop does not snooze", SnoozeStore.load(Phone.ctx))
        Phone.waitForHistory(subject) { it.outcome == Outcome.STOPPED }
        device.pressBack()
    }

    @Test
    fun ringingScreenShowsOnTheLockScreenAndStopWorks() {
        val subject = bookingSubject("lock screen")
        Phone.screenOff()

        gmail("Ticket desk", subject)

        waitForRinging(subject)
        val stop = device.wait(Until.findObject(By.pkg(Phone.PKG).text("Stop")), 15_000)
        assertNotNull("The ringing screen turns the screen on and shows Stop", stop)
        assertTrue("Screen turned on", device.isScreenOn)
        stop!!.click()
        waitUntil("the alarm to stop") { AlarmState.ringing.value == null && !anyAlarmSound() }
    }

    @Test
    fun volumeButtonOnTheRingingScreenSilencesItAndItRingsAgain() {
        val subject = bookingSubject("volume on lock screen")
        Phone.screenOff()
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        device.wait(Until.findObject(By.pkg(Phone.PKG).text("Stop")), 15_000)
            ?: throw AssertionError("Ringing screen did not show. ${Phone.describe()}")
        val ringBefore = audio.getStreamVolume(AudioManager.STREAM_RING)

        device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN)

        checkSnoozedThenRingsAgain(subject)
        assertEquals("The volume button must not change the Ring volume", ringBefore, audio.getStreamVolume(AudioManager.STREAM_RING))
    }

    @Test
    fun volumeButtonSilencesItWhileUsingThePhone() {
        // Phone unlocked and in use: Android shows the alarm as a banner, not the full ringing screen.
        val subject = bookingSubject("volume in use")
        Phone.openHome()
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        waitUntil("the ringtone to play") { ringtonePlaying() }
        val ringBefore = audio.getStreamVolume(AudioManager.STREAM_RING)

        device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN)

        waitUntil("a volume press to silence the alarm", 10_000) { AlarmState.snoozedUntil.value > 0L && !anyAlarmSound() }
        assertEquals("The volume button must not change the Ring volume", ringBefore, audio.getStreamVolume(AudioManager.STREAM_RING))
    }

    private fun checkSnoozedThenRingsAgain(subject: String) {
        waitUntil("the volume press to silence the alarm", 10_000) { AlarmState.snoozedUntil.value > 0L && AlarmState.ringing.value == null }
        waitUntil("the sound to stop", 5_000) { !anyAlarmSound() }
        assertNotNull("Snooze notification shows", Phone.snoozedNotification())
        assertNotNull("Snooze saved for a restart", SnoozeStore.load(Phone.ctx))
        assertNotNull("Android holds the ring-again alarm", Phone.scheduledRing())
        Phone.waitForHistory(subject) { it.outcome == Outcome.SNOOZED }

        // Snooze is 1 minute in these tests.
        Phone.device.wakeUp()
        waitForRinging(subject, timeoutMs = 100_000)
        waitUntil("the ringtone to play again") { ringtonePlaying() }
        assertNull("The snooze notification goes once it rings again", Phone.snoozedNotification())
    }

    @Test
    fun snoozeButtonRingsAgainAfterTheSnoozeTime() {
        val subject = bookingSubject("snooze button")
        Phone.screenOff()
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        val snooze = device.wait(Until.findObject(By.pkg(Phone.PKG).text("Snooze 1 min")), 15_000)
            ?: throw AssertionError("Snooze button did not show. ${Phone.describe()}")
        snooze.click()
        checkSnoozedThenRingsAgain(subject)
    }

    @Test
    fun homeStopEndsARingingAlarmAndASnoozedOne() {
        val subject = bookingSubject("home stop")
        Phone.openHome()
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        Phone.openHome()
        Phone.find("Ringing now")
        Phone.find("Stop").click()
        waitUntil("the alarm to stop") { AlarmState.ringing.value == null && !anyAlarmSound() }

        // Now a snoozed one.
        val second = bookingSubject("home stop snoozed")
        gmail("Ticket desk", second)
        waitForRinging(second)
        Phone.inst.runOnMainSync { app.mailwail.alarm.AlarmController.snooze(Phone.ctx) }
        waitUntil("the snooze") { AlarmState.snoozedUntil.value > 0L }
        Phone.openHome()
        Phone.findStartingWith("Snoozed until")
        Phone.find("Stop").click()

        waitUntil("the snooze to end") { AlarmState.snoozedUntil.value == 0L }
        waitUntil("the snooze notification to go", 5_000) { Phone.snoozedNotification() == null }
        assertNull("Snooze removed from storage", SnoozeStore.load(Phone.ctx))
        assertNull("Android's ring-again alarm cancelled", Phone.scheduledRing())
        Phone.waitForHistory(second) { it.outcome == Outcome.STOPPED }
        Phone.staysTrue("a stopped snooze never rings", 70_000) { AlarmState.ringing.value == null }
    }

    @Test
    fun stopOnTheSnoozeNotificationEndsIt() {
        val subject = bookingSubject("snooze notification stop")
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        Phone.inst.runOnMainSync { app.mailwail.alarm.AlarmController.snooze(Phone.ctx) }
        waitUntil("the snooze notification") { Phone.snoozedNotification() != null }

        device.openNotification()
        val stop = device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("stop alarm", java.util.regex.Pattern.CASE_INSENSITIVE))), 5_000)
            ?: run {
                device.wait(Until.findObject(By.textStartsWith("Snoozed until")), 5_000)?.swipe(androidx.test.uiautomator.Direction.DOWN, 1f)
                device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("stop alarm", java.util.regex.Pattern.CASE_INSENSITIVE))), 5_000)
            }
        assertNotNull("Stop alarm button on the snooze notification", stop)
        stop!!.click()

        waitUntil("the snooze to end") { SnoozeStore.load(Phone.ctx) == null && Phone.snoozedNotification() == null }
        assertNull(Phone.scheduledRing())
        device.pressBack()
    }

    @Test
    fun testAlarmButtonRings() {
        Phone.openHome()
        Phone.find("Test alarm").click()
        waitUntil("the test alarm to ring") { AlarmState.ringing.value?.isTest == true }
        waitUntil("the ringtone to play") { ringtonePlaying() }
    }

    // ---- silent, vibrate and Do Not Disturb ----

    private fun checkQuiet(subject: String) {
        waitUntil("a quiet notification for '$subject'") { Phone.quietNotifications().isNotEmpty() }
        Phone.staysTrue("no ringing, no sound", 4_000) { AlarmState.ringing.value == null && !anyAlarmSound() }
        assertNull("No ringing notification", Phone.ringingNotification())
        Phone.waitForHistory(subject) { it.outcome == Outcome.QUIET }
    }

    @Test
    fun silentModeGivesAQuietNotificationOnly() {
        Phone.setRinger(AudioManager.RINGER_MODE_SILENT)
        val subject = bookingSubject("silent")
        gmail("Ticket desk", subject)
        checkQuiet(subject)
    }

    @Test
    fun vibrateModeWithVibrateOffGivesAQuietNotificationOnly() {
        Phone.repo.updateSettings { it.copy(vibrate = false) }
        Phone.setRinger(AudioManager.RINGER_MODE_VIBRATE)
        val subject = bookingSubject("vibrate off")
        gmail("Ticket desk", subject)
        checkQuiet(subject)
    }

    @Test
    fun vibrateModeWithVibrateOnVibratesWithoutSound() {
        Phone.setRinger(AudioManager.RINGER_MODE_VIBRATE)
        val subject = bookingSubject("vibrate on")
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        Phone.staysTrue("no sound in vibrate mode", 4_000) { !anyAlarmSound() }
        assertTrue("Phone still in vibrate mode", audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE)
    }

    @Test
    fun doNotDisturbGivesAQuietNotificationOnly() {
        Phone.setDnd(true)
        val subject = bookingSubject("dnd")
        gmail("Ticket desk", subject)
        checkQuiet(subject)
    }

    @Test
    fun ringEvenOnSilentRingsOnTheAlarmVolume() {
        Phone.repo.updateSettings { it.copy(ringOnSilent = true) }
        Phone.setRinger(AudioManager.RINGER_MODE_SILENT)
        val alarmBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val subject = bookingSubject("ring on silent")
        gmail("Ticket desk", subject)

        waitForRinging(subject)
        waitUntil("the alarm sound to play") { alarmSoundPlaying() }
        assertFalse("Not on the Ring volume", ringtonePlaying())
        assertEquals("Phone stays on silent", AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        assertEquals("Alarm volume untouched", alarmBefore, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun ringEvenOnSilentAlsoRingsInDoNotDisturb() {
        Phone.repo.updateSettings { it.copy(ringOnSilent = true) }
        Phone.setDnd(true)
        val subject = bookingSubject("ring in dnd")
        gmail("Ticket desk", subject)
        waitForRinging(subject)
        waitUntil("the alarm sound to play") { alarmSoundPlaying() }
    }
}
