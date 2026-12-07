package app.mailwail.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MailWail follows the phone's sound mode unless the person turns on "Ring even on silent". */
class SoundPolicyTest {
    @Test fun normalModeRingsOnTheRingVolume() {
        val p = SoundPolicy.plan(ringOnSilent = false, mode = PhoneMode.NORMAL, dndOn = false, vibrateSetting = true)
        assertEquals(SoundPlan(playSound = true, vibrate = true, useAlarmVolume = false), p)
    }

    @Test fun silentModeMakesNoSoundAndNoVibration() {
        val p = SoundPolicy.plan(false, PhoneMode.SILENT, dndOn = false, vibrateSetting = true)
        assertFalse(p.playSound)
        assertFalse(p.vibrate)
    }

    @Test fun vibrateModeOnlyVibrates() {
        val p = SoundPolicy.plan(false, PhoneMode.VIBRATE, dndOn = false, vibrateSetting = true)
        assertFalse(p.playSound)
        assertTrue(p.vibrate)
        assertFalse(SoundPolicy.plan(false, PhoneMode.VIBRATE, false, vibrateSetting = false).vibrate)
    }

    @Test fun doNotDisturbIsRespected() {
        val p = SoundPolicy.plan(false, PhoneMode.NORMAL, dndOn = true, vibrateSetting = true)
        assertFalse(p.playSound)
        assertFalse(p.vibrate)
    }

    @Test fun ringOnSilentUsesTheAlarmVolumeInEveryMode() {
        for (mode in PhoneMode.entries) for (dnd in listOf(true, false)) {
            val p = SoundPolicy.plan(ringOnSilent = true, mode = mode, dndOn = dnd, vibrateSetting = false)
            assertEquals(SoundPlan(playSound = true, vibrate = false, useAlarmVolume = true), p)
        }
    }

    @Test fun quietOnlyWhenThereIsNoSoundAndNoVibration() {
        assertTrue(SoundPolicy.plan(false, PhoneMode.SILENT, dndOn = false, vibrateSetting = true).isQuiet)
        assertTrue(SoundPolicy.plan(false, PhoneMode.NORMAL, dndOn = true, vibrateSetting = true).isQuiet)
        assertTrue(SoundPolicy.plan(false, PhoneMode.VIBRATE, dndOn = false, vibrateSetting = false).isQuiet)
        assertFalse(SoundPolicy.plan(false, PhoneMode.VIBRATE, dndOn = false, vibrateSetting = true).isQuiet)
        assertFalse(SoundPolicy.plan(false, PhoneMode.NORMAL, dndOn = false, vibrateSetting = false).isQuiet)
        assertFalse(SoundPolicy.plan(true, PhoneMode.SILENT, dndOn = true, vibrateSetting = false).isQuiet)
    }
}
