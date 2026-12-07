package app.mailwail.core

sealed interface Decision {
    data class Ring(val rule: Rule, val alert: MailAlert) : Decision
    data class Ignored(val reason: Reason, val wasMailAlert: Boolean) : Decision

    enum class Reason { NOT_MAIL_APP, NO_TEXT, PAUSED, NO_MATCH, DUPLICATE }
}

/**
 * The one place that decides whether a notification rings the alarm.
 *
 * Gmail can post the same mail more than once (a per-mail alert, a summary of
 * several mails, and updates to either), so a mail whose words were already
 * seen recently does not ring a second time.
 */
class AlarmDecider(
    private val repeatWindowMillis: Long = 30 * 60_000L,
    private val maxRemembered: Int = 50,
) {
    private class Seen(val at: Long, val words: List<String>, val fromSummary: Boolean)

    private val recent = ArrayDeque<Seen>()

    @Synchronized
    fun decide(n: NotificationFields, rules: List<Rule>, armed: Boolean, nowMillis: Long): Decision {
        if (!SourceFilter.isMailApp(n.packageName)) return Decision.Ignored(Decision.Reason.NOT_MAIL_APP, false)
        val alerts = AlertParser.parse(n)
        if (alerts.isEmpty()) return Decision.Ignored(Decision.Reason.NO_TEXT, true)
        if (!armed) return Decision.Ignored(Decision.Reason.PAUSED, true)

        forgetOld(nowMillis)
        var sawDuplicate = false
        for (alert in alerts) {
            val rule = RuleMatcher.firstMatch(rules, alert) ?: continue
            val key = Text.words(alert.subject)
            if (recent.any { sameMail(it.words, it.fromSummary, key, alert.fromSummary) }) {
                sawDuplicate = true
                continue
            }
            remember(nowMillis, key, alert.fromSummary)
            return Decision.Ring(rule, alert)
        }
        return Decision.Ignored(if (sawDuplicate) Decision.Reason.DUPLICATE else Decision.Reason.NO_MATCH, true)
    }

    @Synchronized
    fun reset() = recent.clear()

    private fun forgetOld(now: Long) {
        while (recent.isNotEmpty() && (now - recent.first().at > repeatWindowMillis || now < recent.first().at)) {
            recent.removeFirst()
        }
    }

    private fun remember(now: Long, key: List<String>, fromSummary: Boolean) {
        if (key.isEmpty()) return
        recent.addLast(Seen(now, key, fromSummary))
        while (recent.size > maxRemembered) recent.removeFirst()
    }

    companion object {
        /**
         * Two mails' own alerts are the same mail only when their subjects match
         * exactly. A summary line carries the sender in front, so it is the same
         * mail as an alert whose subject it ends with.
         */
        fun sameMail(a: List<String>, aFromSummary: Boolean, b: List<String>, bFromSummary: Boolean): Boolean =
            if (aFromSummary != bFromSummary) overlaps(a, b) else a.isNotEmpty() && a == b

        /**
         * True when two subjects are the same mail. Gmail's summary lists each
         * mail as "Sender  Subject", so a line that ends with an earlier subject
         * is that mail again. A shorter subject inside a longer one is not:
         * "Bookings open" must not hide "Bookings open for the late show".
         */
        fun overlaps(a: List<String>, b: List<String>): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            if (a == b) return true
            // A one-word subject could hide many different mails, so only an
            // exact repeat counts for it.
            if (a.size < 2 || b.size < 2) return false
            return endsWith(a, b) || endsWith(b, a)
        }

        private fun endsWith(hay: List<String>, tail: List<String>): Boolean =
            tail.size <= hay.size && hay.subList(hay.size - tail.size, hay.size) == tail
    }
}
