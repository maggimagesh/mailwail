package app.mailwail.core

/** The phone's own sound mode, as the quick settings show it. */
enum class PhoneMode { NORMAL, VIBRATE, SILENT }

/**
 * What a ringing alarm may do. MailWail never changes the phone's volume:
 * the sound always plays at the volume the person set on the phone.
 *
 * @property playSound whether to play any sound at all
 * @property vibrate whether to vibrate
 * @property useAlarmVolume true: play on the phone's Alarm volume, like a clock alarm.
 *   false: play on the phone's Ring volume, which silent, vibrate and
 *   Do Not Disturb already turn off.
 */
data class SoundPlan(val playSound: Boolean, val vibrate: Boolean, val useAlarmVolume: Boolean) {
    /** Neither sound nor vibration: MailWail only posts a quiet notification, with no ringing screen. */
    val isQuiet: Boolean get() = !playSound && !vibrate
}

object SoundPolicy {
    /**
     * @param ringOnSilent the "Ring even on silent and Do Not Disturb" switch (off by default)
     * @param dndOn Do Not Disturb is on in any form
     * @param vibrateSetting the "Vibrate" switch
     */
    fun plan(ringOnSilent: Boolean, mode: PhoneMode, dndOn: Boolean, vibrateSetting: Boolean): SoundPlan {
        if (ringOnSilent) return SoundPlan(playSound = true, vibrate = vibrateSetting, useAlarmVolume = true)
        return SoundPlan(
            playSound = mode == PhoneMode.NORMAL && !dndOn,
            vibrate = vibrateSetting && mode != PhoneMode.SILENT && !dndOn,
            useAlarmVolume = false,
        )
    }
}
