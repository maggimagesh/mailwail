package app.mailwail.e2e

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import app.mailwail.MailWailApp
import app.mailwail.alarm.AlarmController
import app.mailwail.alarm.AlarmReceiver
import app.mailwail.alarm.AlarmService
import app.mailwail.alarm.AlarmState
import app.mailwail.alarm.SnoozeStore
import app.mailwail.data.HistoryEntry
import app.mailwail.data.Repository
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

/**
 * The emulator, as the tests see it. The tests run inside MailWail's own
 * process, so they can read the alarm state directly, and they drive the
 * phone with the shell (as adb would) and UiAutomator (as a finger would).
 */
object Phone {
    const val PKG = "app.mailwail"
    private const val GMAIL = "com.google.android.gm/test.fakegmail.PostActivity"
    private const val GMAIL_BG = "com.google.android.gm/test.fakegmail.PostReceiver"
    private const val TAG = "MailWailE2E"

    val inst get() = InstrumentationRegistry.getInstrumentation()
    val ctx: Context get() = inst.targetContext
    val device: UiDevice get() = UiDevice.getInstance(inst)
    val repo: Repository get() = Repository.get(ctx)
    val audio: AudioManager get() = ctx.getSystemService(AudioManager::class.java)
    val nm: NotificationManager get() = ctx.getSystemService(NotificationManager::class.java)

    fun log(msg: String) = Log.i(TAG, msg)

    /** Runs a command as the shell user, like `adb shell`. Words are split on spaces, with no quoting. */
    fun shell(cmd: String): String {
        val pfd = inst.uiAutomation.executeShellCommand(cmd)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    @Volatile private var mailPostedAt = 0L

    private val nextMailId = AtomicInteger((System.currentTimeMillis() % 100_000).toInt())

    /** A new Gmail notification arrives, as if a mail came in. Returns its notification id. */
    fun gmail(sender: String, subject: String, preview: String = ""): Int {
        val id = nextMailId.incrementAndGet()
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        // A background broadcast, as Gmail posts when a mail arrives (0x20: reach it even if stopped).
        val out = shell(
            "am broadcast -f 0x20 -n $GMAIL_BG --es sender ${enc(sender)} --es subject ${enc(subject)} " +
                "--es preview ${enc(preview.ifEmpty { "-" })} --ei id $id",
        )
        mailPostedAt = System.currentTimeMillis()
        log("gmail '$subject' -> ${out.trim()}")
        return id
    }

    private fun since(t: Long) = if (t == 0L) "never" else "${(System.currentTimeMillis() - t) / 1000}s"

    fun clearGmail() {
        shell("am broadcast -f 0x20 -n $GMAIL_BG --es action cancel_all")
    }

    /** A subject no earlier test used, so the duplicate check never hides it. */
    fun bookingSubject(tag: String) = "Booking open for $tag ${System.nanoTime() % 1_000_000}"

    fun waitUntil(what: String, timeoutMs: Long = 20_000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (check()) return
            Thread.sleep(200)
        }
        if (check()) return
        throw AssertionError("Timed out after ${timeoutMs / 1000}s waiting for: $what. ${describe()} ${screen()} ${recentLog()}")
    }

    /** True for the whole period: used to show that something does NOT happen. */
    fun staysTrue(what: String, forMs: Long, check: () -> Boolean) {
        val end = System.currentTimeMillis() + forMs
        while (System.currentTimeMillis() < end) {
            if (!check()) throw AssertionError("Expected to stay true: $what. ${describe()}")
            Thread.sleep(200)
        }
    }

    fun describe(): String =
        "ringing=${AlarmState.ringing.value?.subject} snoozedUntil=${AlarmState.snoozedUntil.value} " +
            "players=${playerUsages()} ringer=${audio.ringerMode} filter=${nm.currentInterruptionFilter} " +
            "notifications=${ours().map { "${it.id}/${it.notification.channelId}" }} " +
            "listener=${app.mailwail.listen.MailAlertListener.connected.value} " +
            "history=${repo.history.value.take(3).map { "${it.subject}:${it.outcome}" }} " +
            "lastMailPostedAgo=${since(mailPostedAt)} listenerLastSawGmailAgo=${since(repo.lastMailAlertAt.value)}"

    /** Usages of the sounds playing on the phone now (AudioAttributes.USAGE_*). */
    fun playerUsages(): List<Int> = audio.activePlaybackConfigurations.map { it.audioAttributes.usage }

    fun ringtonePlaying() = AudioAttributes.USAGE_NOTIFICATION_RINGTONE in playerUsages()
    fun alarmSoundPlaying() = AudioAttributes.USAGE_ALARM in playerUsages()
    fun anyAlarmSound() = ringtonePlaying() || alarmSoundPlaying()

    fun ours(): List<StatusBarNotification> = nm.activeNotifications.toList()
    fun ringingNotification() = ours().firstOrNull { it.id == AlarmService.NOTIFICATION_RINGING && it.notification.channelId == MailWailApp.CHANNEL_ALARM }
    fun snoozedNotification() = ours().firstOrNull { it.id == AlarmService.NOTIFICATION_SNOOZED }
    fun quietNotifications() = ours().filter { it.notification.channelId == MailWailApp.CHANNEL_QUIET }

    /** Android's scheduled "ring again" alarm for a snooze, if one is set. */
    fun scheduledRing(): PendingIntent? = PendingIntent.getBroadcast(
        ctx, 100, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RING),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )

    fun waitForRinging(subject: String, timeoutMs: Long = 20_000) =
        waitUntil("the alarm to ring for '$subject'", timeoutMs) { AlarmState.ringing.value?.subject == subject }

    fun historyFor(subject: String): HistoryEntry? = repo.history.value.firstOrNull { it.subject == subject }

    fun waitForHistory(subject: String, check: (HistoryEntry) -> Boolean) {
        waitUntil("history for '$subject' to show the expected outcome", 10_000) {
            repo.refreshAsync()
            historyFor(subject)?.let(check) == true
        }
    }

    // ---- the phone's sound mode ----

    fun setRinger(mode: Int) {
        if (audio.ringerMode != mode) audio.ringerMode = mode
        waitUntil("ringer mode $mode", 5_000) { audio.ringerMode == mode }
    }

    fun setDnd(on: Boolean) {
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        if (!on) shell("cmd notification set_dnd off")
        waitUntil("Do Not Disturb ${if (on) "on" else "off"}", 5_000) {
            val f = nm.currentInterruptionFilter
            if (on) f != NotificationManager.INTERRUPTION_FILTER_ALL else f == NotificationManager.INTERRUPTION_FILTER_ALL
        }
    }

    // ---- screens ----

    /** Opens MailWail fresh (new task), so it shows the screen its settings call for. */
    fun openHome() {
        dismissSystemDialogs()
        shell("am start -W -n $PKG/.MainActivity -f 0x10008000")
        device.wait(Until.hasObject(By.pkg(PKG).depth(0)), 10_000)
        dismissSystemDialogs()
    }

    /**
     * The emulator is slow, so Android sometimes says its own launcher "isn't responding".
     * Tap Wait, as a person would, so the dialog does not hide MailWail.
     */
    fun dismissSystemDialogs() {
        repeat(3) {
            val wait = device.findObject(By.pkg("android").text("Wait")) ?: return
            log("Closing a system 'isn't responding' dialog")
            wait.click()
            device.waitForIdle(2_000)
        }
    }

    fun find(text: String, timeoutMs: Long = 20_000): UiObject2 =
        device.wait(Until.findObject(By.text(text)), timeoutMs / 2).also { if (it == null) dismissSystemDialogs() }
            ?: device.wait(Until.findObject(By.text(text)), timeoutMs / 2)
            ?: throw AssertionError("'$text' did not show on screen. ${describe()} ${screen()} ${screenshot()}")

    fun findStartingWith(prefix: String, timeoutMs: Long = 20_000): UiObject2 =
        device.wait(Until.findObject(By.textStartsWith(prefix)), timeoutMs)
            ?: throw AssertionError("Text starting '$prefix' did not show on screen. ${describe()} ${screen()}")

    /** MailWail's recent lines in Android's log, and any refusal to start its alarm service. */
    fun recentLog(): String = shell("logcat -d -t 400").lines()
        .filter { l -> listOf("mailwail", "MailWail", "ForegroundService", "AlarmService", "MailAlertListener").any { it in l } }
        .takeLast(25).joinToString(" || ", prefix = "LOG[", postfix = "]")

    /** A small picture of the screen as text, so a failure in CI can be seen without downloading files. */
    fun screenshot(): String = try {
        val full = inst.uiAutomation.takeScreenshot() ?: return "(no screenshot)"
        val small = android.graphics.Bitmap.createScaledBitmap(full, 270, full.height * 270 / full.width, true)
        val out = java.io.ByteArrayOutputStream()
        small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, out)
        "SCREENSHOT_JPEG_BASE64[" + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP) + "]"
    } catch (e: Exception) {
        "(no screenshot: $e)"
    }

    /** What is on screen now, for failure messages: the top activity and every text shown. */
    fun screen(): String {
        val top = shell("dumpsys activity activities").lines()
            .filter { "topResumedActivity" in it || "mResumedActivity" in it }.joinToString(" | ") { it.trim() }
        val out = java.io.ByteArrayOutputStream()
        try { device.dumpWindowHierarchy(out) } catch (e: Exception) { return "top=[$top] (no hierarchy: $e)" }
        val xml = out.toString()
        val texts = Regex("""text="([^"]+)"[^>]*?package="([^"]+)"""").findAll(xml)
            .map { "${it.groupValues[2].substringAfterLast('.')}:${it.groupValues[1]}" }.toList()
        val descs = Regex("""content-desc="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.take(15).toList()
        // Every MailWail node, to see what a person would see.
        val nodes = Regex("""<node [^>]*package="app\.mailwail"[^>]*>""").findAll(xml).map { m ->
            fun attr(n: String) = Regex("""$n="([^"]*)"""").find(m.value)?.groupValues?.get(1).orEmpty()
            "${attr("class").substringAfterLast('.')}[${attr("text")}|${attr("content-desc")}]" +
                (if (attr("clickable") == "true") "(click)" else "") + attr("bounds")
        }.take(60).toList()
        return "screenOn=${device.isScreenOn} fullScreenAllowed=${nm.canUseFullScreenIntent()} top=[$top] " +
            "texts=${texts.take(40)} descs=$descs mailwailNodes=$nodes"
    }

    /** Opens the notification shade and returns the button labelled [label] on one of MailWail's notifications. */
    fun notificationButton(label: String, titleStart: String): UiObject2 {
        val pattern = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(label), java.util.regex.Pattern.CASE_INSENSITIVE)
        device.openNotification()
        device.wait(Until.findObject(By.text(pattern)), 5_000)?.let { return it }
        // Collapsed: tap the notification's own expand arrow to show its buttons.
        device.wait(Until.findObject(By.textStartsWith(titleStart)), 5_000)
            ?: throw AssertionError("Notification '$titleStart' not in the shade. ${describe()} ${screen()}")
        for (expand in device.findObjects(By.res("android:id/expand_button"))) {
            expand.click()
            device.wait(Until.findObject(By.text(pattern)), 3_000)?.let { return it }
        }
        throw AssertionError("No '$label' button on the '$titleStart' notification. ${describe()} ${screen()}")
    }

    /** After each `am instrument`, Android takes a moment to connect MailWail's listener to the new process. */
    fun waitForListener() {
        if (app.mailwail.listen.MailAlertListener.connected.value) return
        app.mailwail.listen.MailAlertListener.reconnect(ctx)
        waitUntil("Android to connect MailWail's notification listener", 60_000) {
            app.mailwail.listen.MailAlertListener.connected.value
        }
    }

    fun screenOff() {
        device.sleep()
        waitUntil("screen off", 5_000) { !device.isScreenOn }
    }

    // ---- a clean phone before and after each test ----

    fun reset() {
        device.wakeUp()
        shell("wm dismiss-keyguard")
        if (AlarmState.ringing.value != null) inst.runOnMainSync { AlarmController.stop(ctx) }
        inst.runOnMainSync { AlarmController.cancelSnooze(ctx, fallback = null) }
        waitUntil("no alarm ringing", 10_000) { AlarmState.ringing.value == null }
        waitUntil("no alarm sound", 10_000) { !anyAlarmSound() }
        AlarmState.clear()
        SnoozeStore.clear(ctx)
        nm.cancelAll()
        clearGmail()
        setDnd(false)
        setRinger(AudioManager.RINGER_MODE_NORMAL)
        repo.decider.reset()
        if (androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(PKG)) waitForListener()
        repo.updateSettings {
            it.copy(
                armed = true, ringOnSilent = false, vibrate = true, startSoft = false, torch = false,
                ringUntilStopped = true, snoozeMinutes = 1, onboardingDone = true,
            )
        }
        device.pressHome()
    }
}
