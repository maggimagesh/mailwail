package app.mailwail.core

/** How long MailWail keeps its list of past alarms. */
object HistoryPolicy {
    const val KEEP_DAYS = 7
    const val MAX_ENTRIES = 100
    private const val DAY_MILLIS = 24 * 60 * 60_000L

    fun cutoff(nowMillis: Long): Long = nowMillis - KEEP_DAYS * DAY_MILLIS
}

/** Keeps every stored setting inside the values the screens offer. */
object SettingsPolicy {
    val SNOOZE_MINUTES = listOf(1, 2, 5, 10, 15)
    const val DEFAULT_SNOOZE = 5
    const val MIN_VOLUME = 10
    const val MAX_VOLUME = 100
    const val DEFAULT_VOLUME = 90
    /** When "Ring until I stop it" is off, the alarm stops after this long. */
    const val AUTO_STOP_MINUTES = 5
    /** "Start soft, get louder" reaches full volume after this long. */
    const val RAMP_SECONDS = 30

    fun snooze(minutes: Int): Int = if (minutes in SNOOZE_MINUTES) minutes else DEFAULT_SNOOZE
    fun volume(percent: Int): Int = percent.coerceIn(MIN_VOLUME, MAX_VOLUME)

    /** Volume for "Start soft, get louder", from 0.15 up to 1.0. */
    fun rampVolume(elapsedMillis: Long): Float {
        if (elapsedMillis <= 0) return 0.15f
        val f = elapsedMillis / (RAMP_SECONDS * 1000f)
        return (0.15f + 0.85f * f).coerceIn(0.15f, 1f)
    }
}

enum class AlarmSound(val label: String) {
    SIREN("Siren"), AIR_HORN("Air horn"), ROOSTER("Rooster"), PHONE("From phone");

    companion object {
        fun fromStored(s: String?): AlarmSound = entries.firstOrNull { it.name == s } ?: SIREN
    }
}
