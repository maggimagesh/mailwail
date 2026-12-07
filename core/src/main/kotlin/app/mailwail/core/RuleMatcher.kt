package app.mailwail.core

/**
 * Decides whether a mail alert fits a rule. A rule word matches the start of
 * a word in the mail, so "booking" also finds "bookings" but not "rebooking".
 * Case, accents and full-width letters are ignored.
 */
object RuleMatcher {
    fun matches(rule: Rule, alert: MailAlert): Boolean {
        if (!rule.isUsable) return false
        val tokens = ArrayList<String>()
        if (Field.SUBJECT in rule.fields) tokens += Text.words(alert.subject)
        if (Field.PREVIEW in rule.fields) tokens += Text.words(alert.preview)
        if (Field.SENDER in rule.fields) tokens += Text.words(alert.sender)
        if (tokens.isEmpty()) return false
        val wanted = rule.words.flatMap { Text.words(it) }.distinct()
        if (wanted.isEmpty()) return false
        val found = wanted.map { w -> tokens.any { it.startsWith(w) } }
        return when (rule.mode) {
            MatchMode.ALL -> found.all { it }
            MatchMode.ANY -> found.any { it }
        }
    }

    /** For the "Try a subject line" box: does this subject alone fit the rule? */
    fun matchesSubject(rule: Rule, subject: String): Boolean =
        matches(rule.copy(enabled = true, fields = setOf(Field.SUBJECT)), MailAlert("", "", subject, ""))

    fun firstMatch(rules: List<Rule>, alert: MailAlert): Rule? = rules.firstOrNull { matches(it, alert) }
}
