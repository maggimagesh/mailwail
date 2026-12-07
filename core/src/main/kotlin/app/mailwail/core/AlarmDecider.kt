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
    private val recent = ArrayDeque<Pair<Long, List<String>>>()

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
            if (recent.any { (_, seen) -> overlaps(seen, key) }) {
                sawDuplicate = true
                continue
            }
            remember(nowMillis, key)
            return Decision.Ring(rule, alert)
        }
        return Decision.Ignored(if (sawDuplicate) Decision.Reason.DUPLICATE else Decision.Reason.NO_MATCH, true)
    }

    @Synchronized
    fun reset() = recent.clear()

    private fun forgetOld(now: Long) {
        while (recent.isNotEmpty() && (now - recent.first().first > repeatWindowMillis || now < recent.first().first)) {
            recent.removeFirst()
        }
    }

    private fun remember(now: Long, key: List<String>) {
        if (key.isEmpty()) return
        recent.addLast(now to key)
        while (recent.size > maxRemembered) recent.removeFirst()
    }

    companion object {
        /** True when one word list appears, in order and unbroken, inside the other. */
        fun overlaps(a: List<String>, b: List<String>): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            if (a == b) return true
            // A one-word subject could hide many different mails, so only an
            // exact repeat counts for it.
            if (a.size < 2 || b.size < 2) return false
            return contains(a, b) || contains(b, a)
        }

        private fun contains(hay: List<String>, needle: List<String>): Boolean {
            if (needle.size > hay.size) return false
            for (start in 0..hay.size - needle.size) {
                var ok = true
                for (j in needle.indices) if (hay[start + j] != needle[j]) { ok = false; break }
                if (ok) return true
            }
            return false
        }
    }
}
