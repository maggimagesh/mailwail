package app.mailwail.core

/** Only alerts from these apps can ever ring the alarm. */
object SourceFilter {
    val MAIL_APPS: Set<String> = setOf(
        "com.google.android.gm",      // Gmail
        "com.google.android.gm.lite", // Gmail Go
    )

    /** Exact package match only: look-alike names are refused. */
    fun isMailApp(packageName: String?): Boolean = packageName != null && packageName in MAIL_APPS
}

/** Turns the text of a Gmail notification into one alert per mail it shows. */
object AlertParser {
    const val MAX_LINES = 10

    fun parse(n: NotificationFields): List<MailAlert> {
        val pkg = n.packageName ?: return emptyList()
        if (!SourceFilter.isMailApp(pkg)) return emptyList()
        val out = ArrayList<MailAlert>()

        val text = cap(n.text)
        val big = cap(n.bigText)
        if (text.isNotBlank() || big.isNotBlank()) {
            val subject = text.ifBlank { big.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty() }
            val preview = when {
                big.isBlank() -> ""
                big.startsWith(subject) -> big.substring(subject.length)
                else -> big
            }.trim()
            out.add(MailAlert(pkg, cap(n.title).trim(), subject.trim(), preview))
        }
        // A summary of several mails lists one line per mail ("Sender  Subject").
        for (line in n.textLines.take(MAX_LINES)) {
            val l = cap(line).trim()
            if (l.isNotEmpty()) out.add(MailAlert(pkg, "", l, "", fromSummary = true))
        }
        return out
    }

    private fun cap(s: String?): String =
        if (s == null) "" else if (s.length > Text.MAX_INPUT_CHARS) s.substring(0, Text.MAX_INPUT_CHARS) else s
}
