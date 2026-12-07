package app.mailwail.data

import app.mailwail.core.AlarmSound
import app.mailwail.core.SettingsPolicy

data class AppSettings(
    val armed: Boolean = true,
    val sound: AlarmSound = AlarmSound.SIREN,
    /** Off: follow the phone's silent, vibrate and Do Not Disturb, on the Ring volume. */
    val ringOnSilent: Boolean = false,
    val vibrate: Boolean = true,
    val startSoft: Boolean = false,
    val torch: Boolean = false,
    val ringUntilStopped: Boolean = true,
    val snoozeMinutes: Int = SettingsPolicy.DEFAULT_SNOOZE,
    val onboardingDone: Boolean = false,
) {
    fun normalized() = copy(
        snoozeMinutes = SettingsPolicy.snooze(snoozeMinutes),
    )
}

/**
 * What became of an alarm. QUIET: the phone was on silent or Do Not Disturb, so
 * only a quiet notification showed. REPLACED: a newer alarm took over from it.
 */
enum class Outcome { RINGING, STOPPED, SNOOZED, MISSED, QUIET, REPLACED }

data class HistoryEntry(
    val id: Long,
    val atMillis: Long,
    val ruleName: String,
    val subject: String,
    val sender: String,
    val outcome: Outcome,
    val isTest: Boolean,
)

enum class TestStage { IDLE, WAITING, PASSED }

/** State of the "Real mail test" screen. */
data class MailTest(
    val stage: TestStage = TestStage.IDLE,
    val startedAt: Long = 0L,
    val passedAt: Long = 0L,
    /** Gmail alerts seen since the test started, matching or not. */
    val alertsSeen: Int = 0,
    /** A Gmail alert arrived during the test but did not fit any rule. */
    val sawUnmatched: Boolean = false,
)
