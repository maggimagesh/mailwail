package app.mailwail.e2e

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import app.mailwail.e2e.Phone.device
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * The first-run setup screen, on a freshly installed MailWail. The script runs
 * [SetupBeforeGrantsTest] before it switches anything on, and [SetupAfterGrantsTest] once every
 * switch is on.
 */
internal object SetupScreen {
    fun openSetup() {
        Phone.repo.updateSettings { it.copy(onboardingDone = false) }
        Phone.openHome()
        Phone.find("Let's make it loud")
    }

    fun scrollTo(text: String) {
        try {
            UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView(text)
        } catch (_: Exception) {
        }
        Phone.find(text)
    }

    /** Taps the Allow button on the same row as [title]. */
    fun allowFor(title: String) {
        repeat(3) { attempt ->
            device.waitForIdle(3_000)
            try {
                val row = Phone.find(title)
                val allows = device.wait(Until.findObjects(By.text("Allow")), 5_000)
                assertTrue("An Allow button shows for '$title'", !allows.isNullOrEmpty())
                allows!!.minByOrNull { kotlin.math.abs(it.visibleCenter.y - row.visibleCenter.y) }!!.click()
                return
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                if (attempt == 2) throw e // the screen was still moving; look again
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
class SetupBeforeGrantsTest {
    private val s = SetupScreen

    @Test
    fun listsEverySwitchAndAllowAsksForNotifications() {
        assertEquals(
            "Fresh install: notifications not allowed yet",
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(Phone.ctx, Manifest.permission.POST_NOTIFICATIONS),
        )
        s.openSetup()
        for (title in listOf("Allow notifications", "Hear your Gmail", "Wake the lock screen", "Ring again on snooze",
            "Never sleep at night", "Try it with a real mail")) s.scrollTo(title)
        s.scrollTo("Finish later")

        // Back to the top; the first Allow is for notifications.
        try { UiScrollable(UiSelector().scrollable(true)).scrollToBeginning(10) } catch (_: Exception) {}
        s.allowFor("Allow notifications")

        // Android's own permission question.
        val allow = device.wait(Until.findObject(By.text(Pattern.compile("Allow", Pattern.CASE_INSENSITIVE)).pkg(Pattern.compile(".*permissioncontroller.*"))), 10_000)
        assertNotNull("Android asks to allow notifications", allow)
        allow!!.click()
        Phone.waitUntil("notifications allowed", 10_000) {
            ContextCompat.checkSelfPermission(Phone.ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }
        Phone.find("Done")
    }

    @Test
    fun hearYourGmailOpensAndroidsNotificationAccessScreen() {
        s.openSetup()
        s.scrollTo("Hear your Gmail")
        s.allowFor("Hear your Gmail")
        val settings = device.wait(Until.hasObject(By.pkg("com.android.settings")), 10_000)
        assertTrue("Android's notification access screen opens", settings)
        device.pressBack()
    }
}

@RunWith(AndroidJUnit4::class)
class SetupAfterGrantsTest {
    private val s = SetupScreen

    @Test
    fun everySwitchShowsDoneAndHomeOpens() {
        s.openSetup()
        for (title in listOf("Allow notifications", "Hear your Gmail", "Wake the lock screen", "Ring again on snooze",
            "Never sleep at night")) s.scrollTo(title)
        s.scrollTo("Done, take me home")
        Phone.find("Done, take me home").click()
        Phone.find("Armed")
        Phone.find("Rings when a mail fits your rules")
        assertTrue(Phone.repo.settings.value.onboardingDone)
    }
}
