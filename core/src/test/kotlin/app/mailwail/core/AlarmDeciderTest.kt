package app.mailwail.core

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AlarmDeciderTest {
    private val rules = listOf(Rule(1L, "Example booking", listOf("example", "booking")))
    private fun gmail(subject: String, lines: List<String> = emptyList()) =
        NotificationFields("com.google.android.gm", title = "Magesh", text = subject, textLines = lines)

    @Test fun ringsForAMatchingGmailAlert() {
        val d = AlarmDecider().decide(gmail("Example bookings open at Venue A"), rules, armed = true, nowMillis = 1_000)
        assertIs<Decision.Ring>(d)
        assertEquals("Example booking", d.rule.name)
    }

    @Test fun pausedNeverRings() {
        val d = AlarmDecider().decide(gmail("Example booking"), rules, armed = false, nowMillis = 1_000)
        assertEquals(Decision.Ignored(Decision.Reason.PAUSED, true), d)
    }

    @Test fun fakeAlertFromAnotherAppNeverRings() {
        for (pkg in listOf("com.evil.app", "com.google.android.gm.evil", "app.mailwail")) {
            val d = AlarmDecider().decide(NotificationFields(pkg, text = "Example booking"), rules, true, 1_000)
            assertEquals(Decision.Ignored(Decision.Reason.NOT_MAIL_APP, false), d)
        }
    }

    @Test fun nonMatchingMailIsReportedAsSeen() {
        val d = AlarmDecider().decide(gmail("Lunch on Friday?"), rules, true, 1_000)
        assertEquals(Decision.Ignored(Decision.Reason.NO_MATCH, true), d)
    }

    @Test fun sameMailPostedAgainRingsOnce() {
        val decider = AlarmDecider()
        assertIs<Decision.Ring>(decider.decide(gmail("Example bookings open"), rules, true, 1_000))
        // Gmail updates the alert, then posts a summary that lists the same mail.
        assertEquals(Decision.Reason.DUPLICATE,
            (decider.decide(gmail("Example bookings open"), rules, true, 5_000) as Decision.Ignored).reason)
        assertEquals(Decision.Reason.DUPLICATE,
            (decider.decide(NotificationFields("com.google.android.gm", title = "2 new messages",
                textLines = listOf("Magesh   Example bookings open")), rules, true, 6_000) as Decision.Ignored).reason)
    }

    @Test fun differentMailRingsAgain() {
        val decider = AlarmDecider()
        assertIs<Decision.Ring>(decider.decide(gmail("Example bookings open at Venue A"), rules, true, 1_000))
        assertIs<Decision.Ring>(decider.decide(gmail("Example bookings open at Venue B"), rules, true, 2_000))
    }

    @Test fun sameMailRingsAgainAfterTheWindow() {
        val decider = AlarmDecider(repeatWindowMillis = 60_000)
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking"), rules, true, 0))
        assertIs<Decision.Ignored>(decider.decide(gmail("Example booking"), rules, true, 59_000))
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking"), rules, true, 61_000))
    }

    @Test fun clockGoingBackwardsDoesNotBlockForever() {
        val decider = AlarmDecider(repeatWindowMillis = 60_000)
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking"), rules, true, 10_000_000))
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking"), rules, true, 5_000))
    }

    @Test fun resetForgetsEarlierMails() {
        val decider = AlarmDecider()
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking test"), rules, true, 0))
        decider.reset()
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking test"), rules, true, 1_000))
    }

    @Test fun overlapNeedsTwoWordsUnlessExact() {
        assertTrue(AlarmDecider.overlaps(listOf("a", "b"), listOf("x", "a", "b")))
        assertEquals(false, AlarmDecider.overlaps(listOf("a", "b"), listOf("x", "a", "b", "y")))
        assertEquals(false, AlarmDecider.overlaps(listOf("a", "b"), listOf("a", "b", "y")))
        assertTrue(AlarmDecider.overlaps(listOf("example"), listOf("example")))
        assertEquals(false, AlarmDecider.overlaps(listOf("example"), listOf("example", "booking")))
        assertEquals(false, AlarmDecider.overlaps(emptyList(), listOf("a")))
    }

    @Test fun shortSubjectDoesNotHideALongerDifferentMail() {
        val decider = AlarmDecider()
        assertIs<Decision.Ring>(decider.decide(gmail("Example bookings open"), rules, true, 1_000))
        assertIs<Decision.Ring>(decider.decide(gmail("Example bookings open for the late show"), rules, true, 2_000))
        assertIs<Decision.Ring>(decider.decide(gmail("Reminder: Example bookings open"), rules, true, 3_000))
        assertIs<Decision.Ring>(decider.decide(gmail("Example bookings"), rules, true, 3_500))
        // The summary line for the first mail is still the same mail.
        assertEquals(Decision.Reason.DUPLICATE,
            (decider.decide(NotificationFields("com.google.android.gm", title = "3 new messages",
                textLines = listOf("Magesh Kumar   Example bookings open")), rules, true, 4_000) as Decision.Ignored).reason)
    }

    @Test fun rememberedListStaysSmall() {
        val decider = AlarmDecider(maxRemembered = 3)
        repeat(10) { assertIs<Decision.Ring>(decider.decide(gmail("Example booking $it"), rules, true, it.toLong())) }
        // The oldest were forgotten, so the first one rings again.
        assertIs<Decision.Ring>(decider.decide(gmail("Example booking 0"), rules, true, 20))
    }
}
