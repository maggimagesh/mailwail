package app.mailwail.core

import java.text.Normalizer

/**
 * Text helpers. Matching never builds a regular expression from user or mail
 * text, so a hostile subject cannot cause catastrophic backtracking (ReDoS).
 */
object Text {
    /** Mail text longer than this is cut before any work is done on it. */
    const val MAX_INPUT_CHARS = 4_000

    /**
     * Folds text for matching: compatibility forms (full-width letters,
     * ligatures) become plain ones, accents are dropped, case is ignored.
     */
    fun fold(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val capped = if (input.length > MAX_INPUT_CHARS) input.substring(0, MAX_INPUT_CHARS) else input
        val decomposed = Normalizer.normalize(capped, Normalizer.Form.NFKD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
            sb.append(ch)
        }
        return sb.toString().lowercase(java.util.Locale.ROOT)
    }

    /** Splits folded text into words made of letters and digits only. */
    fun words(input: String?): List<String> {
        val folded = fold(input)
        if (folded.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val current = StringBuilder()
        var i = 0
        while (i < folded.length) {
            val cp = folded.codePointAt(i)
            if (Character.isLetterOrDigit(cp)) {
                current.appendCodePoint(cp)
            } else if (current.isNotEmpty()) {
                out.add(current.toString())
                current.setLength(0)
            }
            i += Character.charCount(cp)
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }
}
