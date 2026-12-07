package app.mailwail.core

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RuleMatcherTest {
    private val rule = Rule(1L, "Example booking", listOf("example", "booking"))
    private fun subject(s: String) = MailAlert("com.google.android.gm", "Magesh", s, "")
    private fun preview(s: String) = MailAlert("com.google.android.gm", "Magesh", "Hello", s)

    @Test fun matchesTheRealAlertSubjects() {
        assertTrue(RuleMatcher.matches(rule, subject("Example bookings open at Venue A for 1 Jan")))
        assertTrue(RuleMatcher.matches(rule, subject("TEST 3: Example bookings open (alarm check)")))
        assertTrue(RuleMatcher.matches(rule, subject("TEST: Example bookings open at Venue B for 1 Jan")))
    }

    @Test fun ignoresCaseAndPunctuation() {
        assertTrue(RuleMatcher.matches(rule, subject("EXAMPLE BOOKING")))
        assertTrue(RuleMatcher.matches(rule, subject("example-booking!!!")))
        assertTrue(RuleMatcher.matches(rule, subject("Re: Fwd: [Example] booking.")))
        assertTrue(RuleMatcher.matches(rule, subject("Booking for Example")))
        assertTrue(RuleMatcher.matches(rule, subject("Example's booking")))
        assertTrue(RuleMatcher.matches(rule, subject("example\nbooking")))
        assertTrue(RuleMatcher.matches(rule, subject("example\tbooking")))
    }

    @Test fun ignoresAccentsAndFullWidthLetters() {
        assertTrue(RuleMatcher.matches(rule, subject("Ｅｘａｍｐｌｅ ｂｏｏｋｉｎｇ")))
        assertTrue(RuleMatcher.matches(rule, subject("Exámple bóoking")))
        assertTrue(RuleMatcher.matches(rule, subject("EXAMPLE BOOKİNG"))) // Turkish dotted capital I
    }

    @Test fun matchesWordStartOnly() {
        assertTrue(RuleMatcher.matches(rule, subject("Example bookings")))
        assertFalse(RuleMatcher.matches(rule, subject("Example rebooking")))
        assertFalse(RuleMatcher.matches(rule, subject("examplebooking")))
        assertFalse(RuleMatcher.matches(rule, subject("Exam booking")))
    }

    @Test fun allWordsNeedsEveryWord() {
        assertFalse(RuleMatcher.matches(rule, subject("Example trailer out")))
        assertFalse(RuleMatcher.matches(rule, subject("Your booking is confirmed")))
        assertTrue(RuleMatcher.matches(rule.copy(mode = MatchMode.ANY), subject("Your booking is confirmed")))
    }

    @Test fun looksOnlyWhereTheRuleSays() {
        assertTrue(RuleMatcher.matches(rule, preview("Hi, Example booking opened just now")))
        val subjectOnly = rule.copy(fields = setOf(Field.SUBJECT))
        assertFalse(RuleMatcher.matches(subjectOnly, preview("Example booking")))
        val sender = MailAlert("com.google.android.gm", "Example Booking Bot", "Hello", "")
        assertFalse(RuleMatcher.matches(rule, sender))
        assertTrue(RuleMatcher.matches(rule.copy(fields = setOf(Field.SENDER)), sender))
        // Words can be split across subject and preview.
        assertTrue(RuleMatcher.matches(rule, MailAlert("com.google.android.gm", "", "Example", "booking open")))
    }

    @Test fun unusableRulesNeverMatch() {
        val alert = subject("Example booking")
        assertFalse(RuleMatcher.matches(rule.copy(enabled = false), alert))
        assertFalse(RuleMatcher.matches(rule.copy(words = emptyList()), alert))
        assertFalse(RuleMatcher.matches(rule.copy(fields = emptySet()), alert))
        assertFalse(RuleMatcher.matches(rule.copy(words = listOf("", "  ", "!!!")), alert))
    }

    @Test fun emptyAndOddTextIsSafe() {
        assertFalse(RuleMatcher.matches(rule, subject("")))
        assertFalse(RuleMatcher.matches(rule, MailAlert("", "", "", "")))
        assertFalse(RuleMatcher.matches(rule, subject("\u0000\u0001‮﻿")))
        assertFalse(RuleMatcher.matches(rule, subject("\uD800 lone surrogate \uDC00")))
        assertTrue(RuleMatcher.matches(rule, subject("🚨🎬 Example 🎟️ booking 🚨")))
    }

    @Test fun hiddenCharactersCannotSplitWordsToDodgeOrForgeAMatch() {
        // A zero-width space inside a word splits it, which is the safe outcome: no false match.
        assertFalse(RuleMatcher.matches(rule, subject("Exam​ple booking")))
        // Direction overrides do not stop a genuine match.
        assertTrue(RuleMatcher.matches(rule, subject("‮Example booking‬")))
    }

    @Test fun tryBoxUsesSubjectOnlyEvenForDisabledRule() {
        assertTrue(RuleMatcher.matchesSubject(rule.copy(enabled = false, fields = setOf(Field.SENDER)), "Example booking"))
        assertFalse(RuleMatcher.matchesSubject(rule, "Example"))
    }

    @Test fun firstMatchPicksTheFirstFittingRule() {
        val other = Rule(2, "Any show", listOf("show"), MatchMode.ANY)
        val alert = subject("Example booking show")
        kotlin.test.assertEquals(1L, RuleMatcher.firstMatch(listOf(rule, other), alert)?.id)
        kotlin.test.assertEquals(2L, RuleMatcher.firstMatch(listOf(rule.copy(enabled = false), other), alert)?.id)
    }
}
