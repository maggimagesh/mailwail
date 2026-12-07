package app.mailwail

import androidx.test.core.app.ApplicationProvider
import app.mailwail.core.Field
import app.mailwail.core.HistoryPolicy
import app.mailwail.core.MatchMode
import app.mailwail.core.Rule
import app.mailwail.data.MailWailDb
import app.mailwail.data.Outcome
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SQL injection and storage limits for the app's only database. */
@RunWith(RobolectricTestRunner::class)
class DatabaseSecurityTest {
    private lateinit var db: MailWailDb

    @Before fun setUp() {
        db = MailWailDb(ApplicationProvider.getApplicationContext(), null)
    }

    @After fun tearDown() = db.close()

    private val attacks = listOf(
        "'; DROP TABLE history; --",
        "\" OR 1=1 --",
        "x'); DELETE FROM rules; --",
        "1; UPDATE history SET outcome='X'",
        "Robert'); DROP TABLE rules;--",
        "%' OR '%'='",
        "\u0000null byte",
    )

    @Test fun defaultRuleIsSeeded() {
        val rules = db.rules()
        assertEquals(1, rules.size)
        assertEquals(listOf("doomsday", "booking"), rules[0].words)
    }

    @Test fun historyStoresInjectionTextLiterallyAndTablesSurvive() {
        attacks.forEachIndexed { i, a -> db.addHistory(1_000L + i, a, a, a, isTest = false) }
        val rows = db.history()
        assertEquals(attacks.size, rows.size)
        assertTrue(rows.any { it.subject.contains("DROP TABLE history") })
        assertEquals(1, db.rules().size, "rules table must be untouched")
        rows.forEach { assertEquals(Outcome.RINGING, it.outcome) }
    }

    @Test fun ruleNamesAndWordsCannotInject() {
        attacks.forEach { a ->
            db.saveRule(Rule(id = 0, name = a, words = listOf(a, "booking"), mode = MatchMode.ANY, fields = setOf(Field.SUBJECT)))
        }
        val rules = db.rules()
        assertEquals(1 + attacks.size, rules.size)
        rules.forEach { r -> r.words.forEach { w -> assertTrue(w.all { it.isLetterOrDigit() }, "word '$w' must be letters only") } }
    }

    @Test fun updateAndDeleteUseBoundIds() {
        val id = db.saveRule(Rule(id = 0, name = "Mine", words = listOf("concert")))
        db.saveRule(Rule(id = id, name = "Renamed", words = listOf("concert", "tickets")))
        assertEquals("Renamed", db.rules().first { it.id == id }.name)
        db.deleteRule(id)
        assertEquals(1, db.rules().size)
    }

    @Test fun setOutcomeChangesOnlyThatRow() {
        val a = db.addHistory(1L, "r", "s", "x", false)
        val b = db.addHistory(2L, "r", "s", "x", false)
        db.setOutcome(a, Outcome.STOPPED)
        db.setOutcome(-1, Outcome.MISSED) // ignored
        val byId = db.history().associateBy { it.id }
        assertEquals(Outcome.STOPPED, byId.getValue(a).outcome)
        assertEquals(Outcome.RINGING, byId.getValue(b).outcome)
    }

    @Test fun pruneDropsOldRowsAndCapsCount() {
        val now = 100L * 24 * 3600 * 1000
        db.addHistory(HistoryPolicy.cutoff(now) - 1, "old", "old", "old", false)
        repeat(HistoryPolicy.MAX_ENTRIES + 20) { db.addHistory(now - it, "r", "s$it", "x", false) }
        db.prune(now)
        val rows = db.history(500)
        assertEquals(HistoryPolicy.MAX_ENTRIES, rows.size)
        assertTrue(rows.none { it.subject == "old" })
        assertEquals("s0", rows.first().subject, "newest kept first")
    }

    @Test fun storedTextIsCleanedOfHiddenCharacters() {
        db.addHistory(1L, "rule", "Doom‮sday​ booking\n\nnow", "a\u0007b", false)
        val row = db.history().single()
        assertEquals("Doomsday booking now", row.subject)
        assertEquals("a b", row.sender, "control characters become a plain space")
    }

    @Test fun clearHistoryEmptiesIt() {
        db.addHistory(1L, "r", "s", "x", false)
        db.clearHistory()
        assertTrue(db.history().isEmpty())
    }
}
