package app.mailwail

import android.media.session.MediaController
import androidx.test.core.app.ApplicationProvider
import app.mailwail.alarm.VolumeButtons
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Volume buttons silence a ringing alarm once, so it can ring again later. */
@RunWith(RobolectricTestRunner::class)
class VolumeButtonsTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun volumeUpSilencesOnce() {
        var presses = 0
        val buttons = VolumeButtons(context) { presses++ }
        assertTrue(buttons.isListening)
        buttons.handle(1)
        buttons.handle(1)
        buttons.handle(-1)
        assertEquals(1, presses, "only the first press counts")
        assertFalse(buttons.isListening)
        buttons.release()
    }

    @Test fun volumeDownSilencesToo() {
        var presses = 0
        VolumeButtons(context) { presses++ }.apply { handle(-1); release() }
        assertEquals(1, presses)
    }

    @Test fun showingTheVolumeBarDoesNotSilence() {
        var presses = 0
        val buttons = VolumeButtons(context) { presses++ }
        buttons.handle(0)
        assertEquals(0, presses)
        assertTrue(buttons.isListening)
        buttons.release()
    }

    @Test fun volumeIsTakenOverWhileRinging() {
        val buttons = VolumeButtons(context) {}
        assertEquals(MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE, buttons.playbackType)
        buttons.release()
        assertFalse(buttons.isListening)
    }

    @Test fun pressAfterStopDoesNothing() {
        var presses = 0
        val buttons = VolumeButtons(context) { presses++ }
        buttons.release()
        buttons.handle(1)
        buttons.release() // twice is safe
        assertEquals(0, presses)
    }
}
