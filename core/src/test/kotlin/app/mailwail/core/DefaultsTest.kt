package app.mailwail.core

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The starting rule is a placeholder that still catches "bookings open" mails. */
class DefaultsTest {
    private fun subject(s: String) = MailAlert("com.google.android.gm", "Tickets App", s, "")

    @Test fun defaultRuleIsGeneric() {
        val rule = Rule.default()
        assertEquals("Booking open", rule.name)
        assertEquals(listOf("booking", "open"), rule.words)
    }

    @Test fun defaultRuleRingsForBookingOpenMails() {
        val rule = Rule.default()
        assertTrue(RuleMatcher.matches(rule, subject("Show Name bookings open at Venue A")))
        assertTrue(RuleMatcher.matches(rule, subject("Booking now open for Event Name")))
        assertFalse(RuleMatcher.matches(rule, subject("Your booking is confirmed")))
        assertFalse(RuleMatcher.matches(rule, subject("Doors open at 7")))
    }

    @Test fun testMailSubjectFitsTheFirstRule() {
        assertEquals("Booking open test", TestMail.subjectFor(listOf(Rule.default())))
        val mine = Rule(5, "Mine", listOf("concert", "tickets"))
        val subject = TestMail.subjectFor(listOf(mine.copy(enabled = false), Rule(6, "Any", listOf("sale", "drop"), MatchMode.ANY), mine))
        assertEquals("Sale test", subject)
        assertTrue(RuleMatcher.matches(Rule(6, "Any", listOf("sale", "drop"), MatchMode.ANY), subject(subject)))
    }

    @Test fun testMailSubjectFallsBackWhenNoRuleReadsSubjects() {
        assertEquals(TestMail.FALLBACK_SUBJECT, TestMail.subjectFor(emptyList()))
        assertEquals(TestMail.FALLBACK_SUBJECT, TestMail.subjectFor(listOf(Rule(1, "P", listOf("x"), fields = setOf(Field.PREVIEW)))))
    }

    @Test fun everyTestSubjectMatchesItsOwnRule() {
        val rules = listOf(Rule(1, "A", listOf("concert", "tickets")), Rule(2, "B", listOf("ab", "cd", "ef")))
        rules.forEach { r -> assertTrue(RuleMatcher.matches(r, subject(TestMail.subjectFor(listOf(r))))) }
    }
}
