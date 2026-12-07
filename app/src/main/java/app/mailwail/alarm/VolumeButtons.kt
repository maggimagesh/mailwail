package app.mailwail.alarm

import android.content.Context
import android.content.Intent
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState

/**
 * While the alarm rings, the phone's volume buttons silence it, even with the
 * screen off or another app open. MailWail holds a media session whose volume
 * is "remote", so Android hands volume presses to MailWail instead of changing
 * the phone's volume. The first press calls [onPress] once; later presses do
 * nothing. Nothing leaves the phone: the session has no network side.
 */
class VolumeButtons(context: Context, private val onPress: () -> Unit) {
    private var pressed = false
    private var released = false

    private val volume = object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 2, 1) {
        override fun onAdjustVolume(direction: Int) = handle(direction)
    }

    private val session = MediaSession(context, "MailWail alarm").apply {
        setPlaybackToRemote(volume)
        setPlaybackState(
            PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0L, 1f).build(),
        )
        setCallback(object : MediaSession.Callback() {
            // A headset or Bluetooth button press silences it too.
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                handle(1)
                return true
            }
        })
        isActive = true
    }

    /** Up (+1) or down (-1) silences the alarm; 0 means "show the volume bar" and is ignored. */
    fun handle(direction: Int) {
        if (direction == 0 || pressed || released) return
        pressed = true
        onPress()
    }

    val isListening: Boolean get() = !released && !pressed && session.isActive

    internal val playbackType: Int get() = session.controller.playbackInfo?.playbackType ?: -1

    fun release() {
        if (released) return
        released = true
        session.isActive = false
        session.release()
    }
}
