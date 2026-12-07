package app.mailwail.core

import org.junit.Test
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Hostile text: injection strings, ReDoS patterns, huge and odd input. */
class SecurityInputTest {
    private val rule = Rule(1L, "Example booking", listOf("example", "booking"))

    private val sqlInjections = listOf(
        "'; DROP TABLE rules; --",
        "\" OR 1=1 --",
        "example' OR '1'='1",
        "booking'); DELETE FROM history; --",
        "1; ATTACH DATABASE '/sdcard/x.db' AS x; --",
        "%' UNION SELECT name FROM sqlite_master --",
    )

    @Test fun typedRuleWordsCannotCarrySql() {
        for (s in sqlInjections) {
            val words = RuleInput.words(s)
            assertTrue(words.all { w -> w.all { Character.isLetterOrDigit(it) } }, "$s -> $words")
        }
        assertEquals(listOf("drop", "table", "rules"), RuleInput.words("'; DROP TABLE rules; --"))
    }

    @Test fun typedRuleWordsCannotCarryPatterns() {
        assertEquals(listOf("a"), RuleInput.words("(a+)+$"))
        assertEquals(emptyList(), RuleInput.words(".*"))
        assertEquals(listOf("example", "b"), RuleInput.words("^example.*\\b"))
    }

    @Test fun ruleWordLimits() {
        val many = (1..50).joinToString(" ") { "w$it" }
        assertEquals(Rule.MAX_WORDS, RuleInput.words(many).size)
        assertEquals(Rule.MAX_WORD_CHARS, RuleInput.words("x".repeat(500)).single().length)
        assertEquals(listOf("example", "booking"), RuleInput.words("Example example BOOKING", emptyList()))
        assertEquals(listOf("example", "booking"), RuleInput.words("booking", listOf("example")))
    }

    @Test fun ruleNameIsCleaned() {
        assertEquals("My rule", RuleInput.name("   "))
        assertEquals("My rule", RuleInput.name("‮​"))
        assertTrue(RuleInput.name("x".repeat(500)).length <= Rule.MAX_NAME_CHARS)
        assertEquals("'; DROP TABLE rules; --", RuleInput.name("'; DROP TABLE rules; --")) // kept as text, stored with bound args
    }

    @Test fun storedValuesAreReadDefensively() {
        assertEquals(MatchMode.ALL, RuleInput.storedMode("ALL' OR 1=1"))
        assertEquals(MatchMode.ANY, RuleInput.storedMode("ANY"))
        assertEquals(setOf(Field.SUBJECT), RuleInput.storedFields("SUBJECT,EVIL,; DROP"))
        assertEquals(emptySet(), RuleInput.storedFields(null))
    }

    @Test fun redosStringsFinishFast() {
        val attacks = listOf(
            "a".repeat(100_000) + "!",
            "example ".repeat(50_000),
            ("(" + "a".repeat(30) + ")*").repeat(5_000),
            "́".repeat(200_000),        // only combining accents
            "ﷺ".repeat(100_000),              // expands a lot under NFKD
            "𝔡𝔬𝔬𝔪𝔰𝔡𝔞𝔶 ".repeat(30_000),      // surrogate pairs
        )
        val ms = measureTimeMillis {
            for (a in attacks) {
                RuleMatcher.matches(rule, MailAlert("com.google.android.gm", a, a, a))
                DisplayText.clean(a)
                AlarmDecider().decide(NotificationFields("com.google.android.gm", a, a, a, a, List(1000) { a }), listOf(rule), true, 0)
            }
        }
        assertTrue(ms < 5_000, "took $ms ms")
    }

    @Test fun displayTextRemovesDisguises() {
        assertEquals("Example booking", DisplayText.clean("‮Example​ booking‬"))
        assertEquals("a b", DisplayText.clean("a\u0000\u0007\r\n\t b"))
        assertEquals("", DisplayText.clean(null))
        val long = DisplayText.clean("y".repeat(1000), 20)
        assertEquals(20, long.length)
        assertTrue(long.endsWith("…"))
        val emoji = DisplayText.clean("😀".repeat(50), 10)
        assertTrue(emoji.codePoints().allMatch { Character.isValidCodePoint(it) && !(it in 0xD800..0xDFFF) })
    }

    @Test fun settingsStayInRange() {
        assertEquals(5, SettingsPolicy.snooze(7))
        assertEquals(2, SettingsPolicy.snooze(2))
        assertEquals(5, SettingsPolicy.snooze(Int.MIN_VALUE))
        assertEquals(10, SettingsPolicy.volume(-5))
        assertEquals(100, SettingsPolicy.volume(1_000))
        assertEquals(0.15f, SettingsPolicy.rampVolume(-1))
        assertEquals(1f, SettingsPolicy.rampVolume(Long.MAX_VALUE))
        assertEquals(AlarmSound.SIREN, AlarmSound.fromStored("ROOSTER' --"))
        assertEquals(AlarmSound.ROOSTER, AlarmSound.fromStored("ROOSTER"))
    }

    @Test fun historyCutoffIsSevenDays() {
        assertEquals(1_000_000_000L - 7 * 86_400_000L, HistoryPolicy.cutoff(1_000_000_000L))
    }
}
