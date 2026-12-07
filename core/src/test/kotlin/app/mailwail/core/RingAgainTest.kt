package app.mailwail.core

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The "ring again after" time used after a volume press or Snooze. */
class RingAgainTest {
    @Test fun choicesAreShortAndSensible() {
        assertEquals(listOf(1, 2, 5, 10, 15), SettingsPolicy.SNOOZE_MINUTES)
        assertEquals(5, SettingsPolicy.DEFAULT_SNOOZE)
        assertTrue(SettingsPolicy.DEFAULT_SNOOZE in SettingsPolicy.SNOOZE_MINUTES)
    }

    @Test fun everyChoiceIsKeptAndAnythingElseFallsBack() {
        SettingsPolicy.SNOOZE_MINUTES.forEach { assertEquals(it, SettingsPolicy.snooze(it)) }
        listOf(0, -1, 3, 16, 60, Int.MAX_VALUE).forEach { assertEquals(5, SettingsPolicy.snooze(it)) }
    }
}
