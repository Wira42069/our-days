package app.ourdays.memories.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Settings, favourites, hidden items and viewing history. All of it stays on the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val db = object : SQLiteOpenHelper(context, "marks.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE mark(key TEXT PRIMARY KEY, favourite INTEGER NOT NULL DEFAULT 0, hidden INTEGER NOT NULL DEFAULT 0, seen_on INTEGER)")
            db.execSQL("CREATE TABLE file_date(key TEXT PRIMARY KEY, taken INTEGER NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit
    }

    fun favourites() = keys("favourite = 1")
    fun hidden() = keys("hidden = 1")
    fun setFavourite(key: String, on: Boolean) = put("favourite", key, if (on) 1 else 0)
    fun setHidden(key: String, on: Boolean) = put("hidden", key, if (on) 1 else 0)

    fun seen(): Map<String, Long> = buildMap {
        db.readableDatabase.rawQuery("SELECT key, seen_on FROM mark WHERE seen_on IS NOT NULL", null).use {
            while (it.moveToNext()) put(it.getString(0), it.getLong(1))
        }
    }

    fun markSeen(keys: List<String>, day: Long) = transaction { keys.forEach { put("seen_on", it, day) } }

    /** Dates read from inside photos, with 0 for those that have none. */
    fun fileDates(): Map<String, Long> = buildMap {
        db.readableDatabase.rawQuery("SELECT key, taken FROM file_date", null).use {
            while (it.moveToNext()) put(it.getString(0), it.getLong(1))
        }
    }

    fun saveFileDates(dates: Map<String, Long>) = transaction {
        dates.forEach { (key, taken) ->
            db.writableDatabase.execSQL("INSERT OR REPLACE INTO file_date(key, taken) VALUES(?, ?)", arrayOf<Any>(key, taken))
        }
    }

    private fun transaction(work: () -> Unit) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            work()
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
    }

    private fun keys(where: String): Set<String> = buildSet {
        db.readableDatabase.rawQuery("SELECT key FROM mark WHERE $where", null).use {
            while (it.moveToNext()) add(it.getString(0))
        }
    }

    private fun put(column: String, key: String, value: Long) = db.writableDatabase.execSQL(
        "INSERT INTO mark(key, $column) VALUES(?, ?) ON CONFLICT(key) DO UPDATE SET $column = excluded.$column",
        arrayOf<Any>(key, value),
    )

    private fun put(column: String, key: String, value: Int) = put(column, key, value.toLong())

    var albums: Set<Long>
        get() = prefs.getStringSet("albums", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = prefs.edit { putStringSet("albums", v.map { it.toString() }.toSet()) }

    var name: String
        get() = prefs.getString("name", "").orEmpty()
        set(v) = prefs.edit { putString("name", v) }

    var birthday: LocalDate?
        get() = date("birthday")
        set(v) = prefs.edit { putString("birthday", v?.toString()) }

    var together: LocalDate?
        get() = date("together")
        set(v) = prefs.edit { putString("together", v?.toString()) }

    var notify: Boolean
        get() = prefs.getBoolean("notify", false)
        set(v) = prefs.edit { putBoolean("notify", v) }

    /** Minutes after midnight. */
    var notifyAt: Int
        get() = prefs.getInt("notifyAt", 8 * 60)
        set(v) = prefs.edit { putInt("notifyAt", v) }

    var widgetFavouritesOnly: Boolean
        get() = prefs.getBoolean("widgetFavourites", false)
        set(v) = prefs.edit { putBoolean("widgetFavourites", v).remove("widget") }

    /** Editions already used, newest first. */
    var recentEditions: List<Edition>
        get() = prefs.getString("recent", "").orEmpty().split(",").mapNotNull { n -> Edition.entries.find { it.name == n } }
        set(v) = prefs.edit { putString("recent", v.take(12).joinToString(",") { it.name }) }

    fun saveIssue(issue: Issue) = prefs.edit {
        putString(
            "issue",
            JSONObject().put("day", issue.day).put("turn", issue.turn).put("edition", issue.edition.name)
                .put("headline", issue.headline).put("note", issue.note)
                .put("keys", JSONArray(issue.items.map { it.key })).toString(),
        )
    }

    /** The saved issue, without anything that has since been hidden or deleted. */
    fun loadIssue(day: Long, pool: List<Media>): Issue? = runCatching {
        val o = JSONObject(prefs.getString("issue", null) ?: return null)
        if (o.getLong("day") != day) return null
        val byKey = pool.associateBy { it.key }
        val edition = Edition.valueOf(o.getString("edition"))
        val slots = o.getJSONArray("keys").strings().map { byKey[it] }
        val items = if (edition == Edition.THEN_NOW) {
            slots.chunked(2).filter { it.size == 2 && null !in it }.flatten().filterNotNull()
        } else {
            slots.filterNotNull()
        }
        if (items.isEmpty()) null
        else Issue(day, o.getInt("turn"), edition, o.getString("headline"), o.getString("note"), items)
    }.getOrNull()

    fun saveWidgetSet(day: Long, items: List<Media>) = prefs.edit {
        putString("widget", JSONObject().put("day", day).put("keys", JSONArray(items.map { it.key })).toString())
    }

    fun loadWidgetSet(day: Long, pool: List<Media>): List<Media> = runCatching {
        val o = JSONObject(prefs.getString("widget", null) ?: return emptyList())
        if (o.getLong("day") != day) return emptyList()
        val byKey = pool.associateBy { it.key }
        o.getJSONArray("keys").strings().mapNotNull { byKey[it] }
    }.getOrDefault(emptyList())

    private fun date(key: String) = prefs.getString(key, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun JSONArray.strings() = List(length()) { getString(it) }
}
