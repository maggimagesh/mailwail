package app.mailwail.alarm

import android.content.Context

/** A snoozed alarm and when it rings again. */
data class Snooze(val atMillis: Long, val ringing: Ringing)

/**
 * Keeps the snoozed alarm on disk, so a phone restart (which wipes Android's
 * scheduled alarms) or a closed app does not lose it. Private to MailWail.
 */
object SnoozeStore {
    private const val PREFS = "mailwail_snooze"

    fun save(context: Context, atMillis: Long, r: Ringing) {
        prefs(context).edit()
            .putLong("at", atMillis)
            .putLong("id", r.historyId)
            .putString("rule", r.ruleName)
            .putString("subject", r.subject)
            .putString("sender", r.sender)
            .putLong("started", r.startedAt)
            .putBoolean("test", r.isTest)
            .commit()
    }

    fun load(context: Context): Snooze? {
        val p = prefs(context)
        val at = p.getLong("at", 0L)
        if (at <= 0L) return null
        return Snooze(
            at,
            Ringing(
                historyId = p.getLong("id", 0L),
                ruleName = p.getString("rule", null).orEmpty(),
                subject = p.getString("subject", null).orEmpty(),
                sender = p.getString("sender", null).orEmpty(),
                startedAt = p.getLong("started", 0L),
                isTest = p.getBoolean("test", false),
            ),
        )
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
