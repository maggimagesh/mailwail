package app.mailwail.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.mailwail.core.DisplayText
import app.mailwail.core.HistoryPolicy
import app.mailwail.core.Rule
import app.mailwail.core.RuleInput

/**
 * MailWail's only database, private to the app. Every value goes in through
 * ContentValues or bound "?" arguments; no SQL is ever built from text.
 */
class MailWailDb(context: Context, name: String? = NAME) :
    SQLiteOpenHelper(context, name, null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(false)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE rules (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, " +
                "words TEXT NOT NULL, mode TEXT NOT NULL, fields TEXT NOT NULL, enabled INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, " +
                "rule TEXT NOT NULL, subject TEXT NOT NULL, sender TEXT NOT NULL, " +
                "outcome TEXT NOT NULL, is_test INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX history_at ON history(at)")
        db.insert(T_RULES, null, ruleValues(Rule.default()))
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // ---- rules ----

    fun rules(): List<Rule> = readableDatabase.query(T_RULES, null, null, null, null, null, "id ASC").use { c ->
        buildList { while (c.moveToNext()) add(c.toRule()) }
    }

    fun saveRule(rule: Rule): Long {
        val values = ruleValues(rule)
        return if (rule.id <= 0L) {
            writableDatabase.insert(T_RULES, null, values)
        } else {
            writableDatabase.update(T_RULES, values, "id = ?", arrayOf(rule.id.toString()))
            rule.id
        }
    }

    fun deleteRule(id: Long) {
        writableDatabase.delete(T_RULES, "id = ?", arrayOf(id.toString()))
    }

    private fun ruleValues(rule: Rule) = ContentValues().apply {
        put("name", RuleInput.name(rule.name))
        put("words", RuleInput.words(rule.words.joinToString(" ")).joinToString(" "))
        put("mode", rule.mode.name)
        put("fields", rule.fields.joinToString(",") { it.name })
        put("enabled", if (rule.enabled) 1 else 0)
    }

    private fun Cursor.toRule() = Rule(
        id = getLong(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        words = RuleInput.storedWords(getString(getColumnIndexOrThrow("words"))),
        mode = RuleInput.storedMode(getString(getColumnIndexOrThrow("mode"))),
        fields = RuleInput.storedFields(getString(getColumnIndexOrThrow("fields"))),
        enabled = getInt(getColumnIndexOrThrow("enabled")) == 1,
    )

    // ---- history ----

    fun addHistory(atMillis: Long, ruleName: String, subject: String, sender: String, isTest: Boolean): Long {
        val values = ContentValues().apply {
            put("at", atMillis)
            put("rule", DisplayText.clean(ruleName, 60))
            put("subject", DisplayText.clean(subject, 300))
            put("sender", DisplayText.clean(sender, 80))
            put("outcome", Outcome.RINGING.name)
            put("is_test", if (isTest) 1 else 0)
        }
        return writableDatabase.insert(T_HISTORY, null, values)
    }

    fun setOutcome(id: Long, outcome: Outcome) {
        if (id <= 0L) return
        val values = ContentValues().apply { put("outcome", outcome.name) }
        writableDatabase.update(T_HISTORY, values, "id = ?", arrayOf(id.toString()))
    }

    fun history(limit: Int = HistoryPolicy.MAX_ENTRIES): List<HistoryEntry> =
        readableDatabase.query(T_HISTORY, null, null, null, null, null, "at DESC, id DESC", limit.coerceIn(1, 500).toString())
            .use { c -> buildList { while (c.moveToNext()) add(c.toHistory()) } }

    /** Deletes alarms older than seven days, and keeps at most the newest 100. */
    fun prune(nowMillis: Long) {
        val db = writableDatabase
        db.delete(T_HISTORY, "at < ?", arrayOf(HistoryPolicy.cutoff(nowMillis).toString()))
        db.delete(
            T_HISTORY,
            "id NOT IN (SELECT id FROM history ORDER BY at DESC, id DESC LIMIT ?)",
            arrayOf(HistoryPolicy.MAX_ENTRIES.toString()),
        )
    }

    fun clearHistory() {
        writableDatabase.delete(T_HISTORY, null, null)
    }

    private fun Cursor.toHistory() = HistoryEntry(
        id = getLong(getColumnIndexOrThrow("id")),
        atMillis = getLong(getColumnIndexOrThrow("at")),
        ruleName = getString(getColumnIndexOrThrow("rule")),
        subject = getString(getColumnIndexOrThrow("subject")),
        sender = getString(getColumnIndexOrThrow("sender")),
        outcome = Outcome.entries.firstOrNull { it.name == getString(getColumnIndexOrThrow("outcome")) } ?: Outcome.MISSED,
        isTest = getInt(getColumnIndexOrThrow("is_test")) == 1,
    )

    companion object {
        const val NAME = "mailwail.db"
        const val VERSION = 1
        private const val T_RULES = "rules"
        private const val T_HISTORY = "history"
    }
}
