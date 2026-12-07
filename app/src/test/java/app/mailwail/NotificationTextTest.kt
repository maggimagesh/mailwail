package app.mailwail

import android.app.Notification
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import app.mailwail.core.AlarmDecider
import app.mailwail.core.Decision
import app.mailwail.core.Rule
import app.mailwail.listen.NotificationText
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class NotificationTextTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val gmail = "com.google.android.gm"

    private fun build(block: Notification.Builder.() -> Unit): Notification =
        Notification.Builder(context, "x").setSmallIcon(android.R.drawable.ic_dialog_email).apply(block).build()

    @Test fun readsTitleTextAndBigText() {
        val n = build {
            setContentTitle("Tickets App")
            setContentText("Example booking open")
            style = Notification.BigTextStyle().bigText("Example booking open\nBook now for 1 Jan")
        }
        val f = assertNotNull(NotificationText.from(gmail, n))
        assertEquals("Tickets App", f.title)
        assertEquals("Example booking open", f.text)
        assertTrue(f.bigText!!.contains("1 Jan"))
    }

    @Test fun readsInboxLines() {
        val n = build {
            setContentTitle("2 new messages")
            style = Notification.InboxStyle().addLine("Alice   Lunch").addLine("Venue A   Example booking open")
        }
        val f = assertNotNull(NotificationText.from(gmail, n))
        assertEquals(2, f.textLines.size)
    }

    @Test fun nullInputsGiveNull() {
        assertNull(NotificationText.from(null, build {}))
        assertNull(NotificationText.from(gmail, null))
    }

    @Test fun wrongTypesInExtrasDoNotCrash() {
        val n = build {}
        n.extras.putInt(Notification.EXTRA_TEXT, 42)
        n.extras.putBundle(Notification.EXTRA_TITLE, Bundle())
        n.extras.putString(Notification.EXTRA_TEXT_LINES, "not an array")
        val f = assertNotNull(NotificationText.from(gmail, n))
        assertNull(f.text)
        assertTrue(f.textLines.isEmpty())
    }

    @Test fun gmailAlertRingsAndOtherAppsDoNot() {
        val n = build { setContentTitle("Venue A"); setContentText("Example booking is open") }
        val decider = AlarmDecider()
        val rules = listOf(Rule(1L, "Example booking", listOf("example", "booking")))
        assertIs<Decision.Ring>(decider.decide(NotificationText.from(gmail, n)!!, rules, true, 1_000L))
        assertIs<Decision.Ignored>(AlarmDecider().decide(NotificationText.from("com.evil.fake.gm", n)!!, rules, true, 1_000L))
    }
}
