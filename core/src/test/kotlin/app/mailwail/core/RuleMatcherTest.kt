package app.mailwail.core

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RuleMatcherTest {
    private val rule = Rule.default()
    private fun subject(s: String) = MailAlert("com.google.android.gm", "Magesh", s, "")
    private fun preview(s: String) = MailAlert("com.google.android.gm", "Magesh", "Hello", s)

    @Test fun matchesTheRealAlertSubjects() {
        assertTrue(RuleMatcher.matches(rule, subject("Doomsday bookings open at Rakki for 17 Dec")))
        assertTrue(RuleMatcher.matches(rule, subject("TEST 3: Doomsday bookings open (alarm check)")))
        assertTrue(RuleMatcher.matches(rule, subject("TEST: Doomsday bookings open at Vettri for 17 Dec")))
    }

    @Test fun ignoresCaseAndPunctuation() {
        assertTrue(RuleMatcher.matches(rule, subject("DOOMSDAY BOOKING")))
        assertTrue(RuleMatcher.matches(rule, subject("doomsday-booking!!!")))
        assertTrue(RuleMatcher.matches(rule, subject("Re: Fwd: [Doomsday] booking.")))
        assertTrue(RuleMatcher.matches(rule, subject("Booking for Doomsday")))
        assertTrue(RuleMatcher.matches(rule, subject("Doomsday's booking")))
        assertTrue(RuleMatcher.matches(rule, subject("doomsday\nbooking")))
        assertTrue(RuleMatcher.matches(rule, subject("doomsday\tbooking")))
    }

    @Test fun ignoresAccentsAndFullWidthLetters() {
        assertTrue(RuleMatcher.matches(rule, subject("Ｄｏｏｍｓｄａｙ ｂｏｏｋｉｎｇ")))
        assertTrue(RuleMatcher.matches(rule, subject("Doomsdáy bóoking")))
        assertTrue(RuleMatcher.matches(rule, subject("DOOMSDAY BOOKİNG"))) // Turkish dotted capital I
    }

    @Test fun matchesWordStartOnly() {
        assertTrue(RuleMatcher.matches(rule, subject("Doomsday bookings")))
        assertFalse(RuleMatcher.matches(rule, subject("Doomsday rebooking")))
        assertFalse(RuleMatcher.matches(rule, subject("doomsdaybooking")))
        assertFalse(RuleMatcher.matches(rule, subject("Doom booking")))
    }

    @Test fun allWordsNeedsEveryWord() {
        assertFalse(RuleMatcher.matches(rule, subject("Doomsday trailer out")))
        assertFalse(RuleMatcher.matches(rule, subject("Your booking is confirmed")))
        assertTrue(RuleMatcher.matches(rule.copy(mode = MatchMode.ANY), subject("Your booking is confirmed")))
    }

    @Test fun looksOnlyWhereTheRuleSays() {
        assertTrue(RuleMatcher.matches(rule, preview("Hi, Doomsday booking opened just now")))
        val subjectOnly = rule.copy(fields = setOf(Field.SUBJECT))
        assertFalse(RuleMatcher.matches(subjectOnly, preview("Doomsday booking")))
        val sender = MailAlert("com.google.android.gm", "Doomsday Booking Bot", "Hello", "")
        assertFalse(RuleMatcher.matches(rule, sender))
        assertTrue(RuleMatcher.matches(rule.copy(fields = setOf(Field.SENDER)), sender))
        // Words can be split across subject and preview.
        assertTrue(RuleMatcher.matches(rule, MailAlert("com.google.android.gm", "", "Doomsday", "booking open")))
    }

    @Test fun unusableRulesNeverMatch() {
        val alert = subject("Doomsday booking")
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
        assertTrue(RuleMatcher.matches(rule, subject("🚨🎬 Doomsday 🎟️ booking 🚨")))
    }

    @Test fun hiddenCharactersCannotSplitWordsToDodgeOrForgeAMatch() {
        // A zero-width space inside a word splits it, which is the safe outcome: no false match.
        assertFalse(RuleMatcher.matches(rule, subject("Dooms​day booking")))
        // Direction overrides do not stop a genuine match.
        assertTrue(RuleMatcher.matches(rule, subject("‮Doomsday booking‬")))
    }

    @Test fun tryBoxUsesSubjectOnlyEvenForDisabledRule() {
        assertTrue(RuleMatcher.matchesSubject(rule.copy(enabled = false, fields = setOf(Field.SENDER)), "Doomsday booking"))
        assertFalse(RuleMatcher.matchesSubject(rule, "Doomsday"))
    }

    @Test fun firstMatchPicksTheFirstFittingRule() {
        val other = Rule(2, "Any movie", listOf("movie"), MatchMode.ANY)
        val alert = subject("Doomsday booking movie")
        kotlin.test.assertEquals(1L, RuleMatcher.firstMatch(listOf(rule, other), alert)?.id)
        kotlin.test.assertEquals(2L, RuleMatcher.firstMatch(listOf(rule.copy(enabled = false), other), alert)?.id)
    }
}
