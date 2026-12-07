package app.mailwail.data

import android.content.Context
import android.content.SharedPreferences
import app.mailwail.core.AlarmDecider
import app.mailwail.core.AlarmSound
import app.mailwail.core.Rule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The app's single source of truth: settings in private SharedPreferences,
 * rules and alarm history in the private database. Nothing here leaves the
 * phone, and Android backup is turned off for all of it.
 */
class Repository private constructor(context: Context, dbName: String?) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val db = MailWailDb(app, dbName)
    private val io: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "mailwail-io") }

    /** Remembers recent mails so one mail never rings twice. */
    val decider = AlarmDecider()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _rules = MutableStateFlow<List<Rule>>(emptyList())
    val rules: StateFlow<List<Rule>> = _rules.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private val _mailTest = MutableStateFlow(readMailTest())
    val mailTest: StateFlow<MailTest> = _mailTest.asStateFlow()

    /** When Gmail last showed an alert that MailWail saw, or 0. */
    private val _lastMailAlertAt = MutableStateFlow(prefs.getLong(K_LAST_ALERT, 0L))
    val lastMailAlertAt: StateFlow<Long> = _lastMailAlertAt.asStateFlow()

    init {
        io.execute { reloadAll() }
    }

    // ---- reading on background threads (listener, service) ----

    fun loadRules(): List<Rule> = db.rules().also { _rules.value = it }

    fun reloadAll() {
        db.prune(System.currentTimeMillis())
        _rules.value = db.rules()
        _history.value = db.history()
    }

    fun refreshAsync() = io.execute { reloadAll() }

    // ---- settings ----

    fun updateSettings(change: (AppSettings) -> AppSettings) {
        val next = change(_settings.value).normalized()
        prefs.edit()
            .putBoolean("armed", next.armed)
            .putString("sound", next.sound.name)
            .putBoolean(KEY_RING_ON_SILENT, next.ringOnSilent)
            .putBoolean("vibrate", next.vibrate)
            .putBoolean("start_soft", next.startSoft)
            .putBoolean("torch", next.torch)
            .putBoolean("ring_until_stopped", next.ringUntilStopped)
            .putInt("snooze", next.snoozeMinutes)
            .putBoolean("onboarding_done", next.onboardingDone)
            .apply()
        _settings.value = next
    }

    private fun readSettings() = AppSettings(
        armed = prefs.getBoolean("armed", true),
        sound = AlarmSound.fromStored(prefs.getString("sound", null)),
        ringOnSilent = prefs.getBoolean(KEY_RING_ON_SILENT, false),
        vibrate = prefs.getBoolean("vibrate", true),
        startSoft = prefs.getBoolean("start_soft", false),
        torch = prefs.getBoolean("torch", false),
        ringUntilStopped = prefs.getBoolean("ring_until_stopped", true),
        snoozeMinutes = prefs.getInt("snooze", AppSettings().snoozeMinutes),
        onboardingDone = prefs.getBoolean("onboarding_done", false),
    ).normalized()

    // ---- rules ----

    fun saveRule(rule: Rule) = io.execute {
        db.saveRule(rule)
        _rules.value = db.rules()
    }

    fun deleteRule(id: Long) = io.execute {
        db.deleteRule(id)
        _rules.value = db.rules()
    }

    // ---- history ----

    /** Called on a background thread when an alarm starts. Returns the history row id. */
    fun recordAlarm(atMillis: Long, ruleName: String, subject: String, sender: String, isTest: Boolean): Long {
        val id = db.addHistory(atMillis, ruleName, subject, sender, isTest)
        db.prune(atMillis)
        _history.value = db.history()
        return id
    }

    fun setOutcome(id: Long, outcome: Outcome) = io.execute {
        db.setOutcome(id, outcome)
        _history.value = db.history()
    }

    fun clearHistory() = io.execute {
        db.clearHistory()
        _history.value = emptyList()
    }

    // ---- real mail test and diagnostics ----

    fun noteMailAlertSeen(atMillis: Long, matched: Boolean) {
        prefs.edit().putLong(K_LAST_ALERT, atMillis).apply()
        _lastMailAlertAt.value = atMillis
        _mailTest.update { t ->
            if (t.stage != TestStage.WAITING) t
            else t.copy(alertsSeen = t.alertsSeen + 1, sawUnmatched = t.sawUnmatched || !matched)
        }
        saveMailTest()
    }

    fun startMailTest(nowMillis: Long) {
        decider.reset() // a repeated test subject must ring again
        _mailTest.value = MailTest(stage = TestStage.WAITING, startedAt = nowMillis)
        saveMailTest()
    }

    fun markMailTestPassed(nowMillis: Long) {
        _mailTest.update { if (it.stage == TestStage.WAITING) it.copy(stage = TestStage.PASSED, passedAt = nowMillis) else it }
        saveMailTest()
    }

    fun resetMailTest() {
        val passedAt = _mailTest.value.passedAt
        _mailTest.value = MailTest(passedAt = passedAt)
        saveMailTest()
    }

    private fun readMailTest() = MailTest(
        stage = TestStage.entries.firstOrNull { it.name == prefs.getString("test_stage", null) } ?: TestStage.IDLE,
        startedAt = prefs.getLong("test_started", 0L),
        passedAt = prefs.getLong("test_passed", 0L),
        alertsSeen = prefs.getInt("test_seen", 0),
        sawUnmatched = prefs.getBoolean("test_unmatched", false),
    )

    private fun saveMailTest() {
        val t = _mailTest.value
        prefs.edit()
            .putString("test_stage", t.stage.name)
            .putLong("test_started", t.startedAt)
            .putLong("test_passed", t.passedAt)
            .putInt("test_seen", t.alertsSeen)
            .putBoolean("test_unmatched", t.sawUnmatched)
            .apply()
    }

    companion object {
        private const val PREFS = "mailwail_settings"
        /** New name in 1.0.11: older builds saved "ring_on_silent" as on, and now everyone starts by following the phone. */
        internal const val KEY_RING_ON_SILENT = "ring_on_silent_v2"
        private const val K_LAST_ALERT = "last_mail_alert_at"

        @Volatile private var instance: Repository? = null

        fun get(context: Context): Repository =
            instance ?: synchronized(this) { instance ?: Repository(context, MailWailDb.NAME).also { instance = it } }

        /** Tests only: an in-memory database and a fresh instance. */
        internal fun forTest(context: Context): Repository = Repository(context, null).also { instance = it }
    }
}
