package app.mailwail.alarm

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The alarm that is ringing or snoozed. Text is already cleaned for display. */
data class Ringing(
    val historyId: Long,
    val ruleName: String,
    val subject: String,
    val sender: String,
    val startedAt: Long,
    val isTest: Boolean,
) {
    fun putInto(intent: Intent): Intent = intent
        .putExtra(X_ID, historyId)
        .putExtra(X_RULE, ruleName)
        .putExtra(X_SUBJECT, subject)
        .putExtra(X_SENDER, sender)
        .putExtra(X_STARTED, startedAt)
        .putExtra(X_TEST, isTest)

    companion object {
        private const val X_ID = "app.mailwail.extra.ID"
        private const val X_RULE = "app.mailwail.extra.RULE"
        private const val X_SUBJECT = "app.mailwail.extra.SUBJECT"
        private const val X_SENDER = "app.mailwail.extra.SENDER"
        private const val X_STARTED = "app.mailwail.extra.STARTED"
        private const val X_TEST = "app.mailwail.extra.TEST"

        fun from(intent: Intent?): Ringing? {
            if (intent == null || !intent.hasExtra(X_RULE)) return null
            return try {
                Ringing(
                    historyId = intent.getLongExtra(X_ID, 0L),
                    ruleName = intent.getStringExtra(X_RULE).orEmpty(),
                    subject = intent.getStringExtra(X_SUBJECT).orEmpty(),
                    sender = intent.getStringExtra(X_SENDER).orEmpty(),
                    startedAt = intent.getLongExtra(X_STARTED, 0L),
                    isTest = intent.getBooleanExtra(X_TEST, false),
                )
            } catch (_: RuntimeException) {
                null
            }
        }
    }
}

/** What the screens show: the alarm ringing now, and a snooze in progress. */
object AlarmState {
    private val _ringing = MutableStateFlow<Ringing?>(null)
    val ringing: StateFlow<Ringing?> = _ringing.asStateFlow()

    private val _snoozedUntil = MutableStateFlow(0L)
    val snoozedUntil: StateFlow<Long> = _snoozedUntil.asStateFlow()

    fun ringing(r: Ringing) {
        _snoozedUntil.value = 0L
        _ringing.value = r
    }

    fun snoozed(untilMillis: Long) {
        _ringing.value = null
        _snoozedUntil.value = untilMillis
    }

    /** The snooze ended or was stopped; an alarm ringing now keeps ringing. */
    fun clearSnooze() {
        _snoozedUntil.value = 0L
    }

    fun clear() {
        _ringing.value = null
        _snoozedUntil.value = 0L
    }
}
