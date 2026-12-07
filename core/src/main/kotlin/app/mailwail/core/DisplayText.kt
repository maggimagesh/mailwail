package app.mailwail.core

/**
 * Makes untrusted mail text safe to show on screen: removes control
 * characters, direction overrides that can disguise text, and invisible
 * characters, folds whitespace and caps the length.
 */
object DisplayText {
    const val DEFAULT_MAX = 200

    private fun isHidden(cp: Int): Boolean = when (cp) {
        in 0x202A..0x202E, in 0x2066..0x2069, 0x200E, 0x200F, 0x061C -> true // direction controls
        in 0x200B..0x200D, 0x2060, 0xFEFF, 0x00AD -> true // zero-width and soft hyphen
        else -> false
    }

    fun clean(input: String?, max: Int = DEFAULT_MAX): String {
        if (input.isNullOrEmpty()) return ""
        require(max > 1) { "max must be greater than 1" }
        val src = if (input.length > Text.MAX_INPUT_CHARS) input.substring(0, Text.MAX_INPUT_CHARS) else input
        val sb = StringBuilder()
        var lastWasSpace = true
        var i = 0
        while (i < src.length) {
            val cp = src.codePointAt(i)
            i += Character.charCount(cp)
            if (isHidden(cp)) continue
            val type = Character.getType(cp)
            val isSpace = Character.isWhitespace(cp) || Character.isSpaceChar(cp) ||
                type == Character.CONTROL.toInt() || type == Character.LINE_SEPARATOR.toInt() ||
                type == Character.PARAGRAPH_SEPARATOR.toInt()
            if (isSpace) {
                if (!lastWasSpace) sb.append(' ')
                lastWasSpace = true
                continue
            }
            if (type == Character.FORMAT.toInt() || type == Character.UNASSIGNED.toInt() ||
                type == Character.PRIVATE_USE.toInt() || type == Character.SURROGATE.toInt()
            ) continue
            sb.appendCodePoint(cp)
            lastWasSpace = false
        }
        var out = sb.toString().trimEnd()
        if (out.length > max) {
            var cut = max - 1
            if (Character.isLowSurrogate(out[cut]) && cut > 0) cut-- // never split a surrogate pair
            out = out.substring(0, cut).trimEnd() + "…"
        }
        return out
    }
}
