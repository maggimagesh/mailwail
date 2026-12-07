package app.mailwail.core

enum class MatchMode { ALL, ANY }

enum class Field { SUBJECT, PREVIEW, SENDER }

/** One alarm rule, for example the words "booking" and "open". */
data class Rule(
    val id: Long,
    val name: String,
    val words: List<String>,
    val mode: MatchMode = MatchMode.ALL,
    val fields: Set<Field> = setOf(Field.SUBJECT, Field.PREVIEW),
    val enabled: Boolean = true,
) {
    /** A rule can ring only when it is on, has a word and looks somewhere. */
    val isUsable: Boolean get() = enabled && words.isNotEmpty() && fields.isNotEmpty()

    companion object {
        const val MAX_WORDS = 10
        const val MAX_WORD_CHARS = 40
        const val MAX_NAME_CHARS = 40

        fun default(id: Long = 1L) = Rule(
            id = id,
            name = "Booking open",
            words = listOf("booking", "open"),
            mode = MatchMode.ALL,
            fields = setOf(Field.SUBJECT, Field.PREVIEW),
            enabled = true,
        )
    }
}

/** Cleans what a person types into a rule before it is stored or used. */
object RuleInput {
    /**
     * Turns typed text into rule words: folded, split on anything that is not
     * a letter or digit, no duplicates, each at most [Rule.MAX_WORD_CHARS].
     * Symbols such as quotes, `;`, `*` or brackets never survive, so nothing
     * typed can act as SQL or a pattern.
     */
    fun words(typed: String?, existing: List<String> = emptyList()): List<String> {
        val out = LinkedHashSet(existing)
        for (w in Text.words(typed)) {
            if (out.size >= Rule.MAX_WORDS) break
            out.add(if (w.length > Rule.MAX_WORD_CHARS) w.substring(0, Rule.MAX_WORD_CHARS) else w)
        }
        return out.toList()
    }

    fun name(typed: String?): String {
        val cleaned = DisplayText.clean(typed, Rule.MAX_NAME_CHARS)
        return cleaned.ifBlank { "My rule" }
    }

    /** Reads a stored word list back, dropping anything that is not a clean word. */
    fun storedWords(stored: String?): List<String> = words(stored)

    fun storedFields(stored: String?): Set<Field> =
        stored.orEmpty().split(',').mapNotNull { s -> Field.entries.firstOrNull { it.name == s.trim() } }.toSet()

    fun storedMode(stored: String?): MatchMode =
        MatchMode.entries.firstOrNull { it.name == stored } ?: MatchMode.ALL
}

/** The subject to send yourself for the real mail test. */
object TestMail {
    const val FALLBACK_SUBJECT = "Booking open test"

    /**
     * Builds a subject from the first rule that is on and looks at subjects, so
     * the test mail always fits the person's own words. Gmail shows the subject
     * in its alert, which is why a rule that only reads previews is skipped.
     */
    fun subjectFor(rules: List<Rule>): String {
        val rule = rules.firstOrNull { it.isUsable && Field.SUBJECT in it.fields } ?: return FALLBACK_SUBJECT
        val words = if (rule.mode == MatchMode.ALL) rule.words else rule.words.take(1)
        val text = words.joinToString(" ").replaceFirstChar { it.uppercaseChar() }
        return "$text test"
    }
}
