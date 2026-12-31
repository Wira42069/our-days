package app.ourdays.memories.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Settings, favourites, hidden items, memory notes, colour cache and viewing history. All stays on the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val db = object : SQLiteOpenHelper(context, "marks.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE mark(key TEXT PRIMARY KEY, favourite INTEGER NOT NULL DEFAULT 0, " +
                    "hidden INTEGER NOT NULL DEFAULT 0, seen_on INTEGER, note TEXT, note_at INTEGER)",
            )
            db.execSQL("CREATE TABLE file_date(key TEXT PRIMARY KEY, taken INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE photo_hue(key TEXT PRIMARY KEY, hue REAL NOT NULL, sat REAL NOT NULL, light REAL NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
            if (from < 2) {
                db.execSQL("ALTER TABLE mark ADD COLUMN note TEXT")
                db.execSQL("ALTER TABLE mark ADD COLUMN note_at INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS photo_hue(key TEXT PRIMARY KEY, hue REAL NOT NULL, sat REAL NOT NULL, light REAL NOT NULL)")
            }
        }
    }

    fun favourites() = keys("favourite = 1")
    fun hidden() = keys("hidden = 1")
    fun setFavourite(key: String, on: Boolean) = put("favourite", key, if (on) 1 else 0)
    fun setHidden(key: String, on: Boolean) = put("hidden", key, if (on) 1 else 0)

    fun notes(): Map<String, String> = buildMap {
        db.readableDatabase.rawQuery("SELECT key, note FROM mark WHERE note IS NOT NULL AND note != ''", null).use {
            while (it.moveToNext()) put(it.getString(0), it.getString(1))
        }
    }

    fun noteDates(): Map<String, Long> = buildMap {
        db.readableDatabase.rawQuery("SELECT key, note_at FROM mark WHERE note IS NOT NULL AND note != '' AND note_at IS NOT NULL", null).use {
            while (it.moveToNext()) put(it.getString(0), it.getLong(1))
        }
    }

    fun setNote(key: String, text: String, day: Long) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            db.writableDatabase.execSQL(
                "INSERT INTO mark(key, note, note_at) VALUES(?, NULL, NULL) ON CONFLICT(key) DO UPDATE SET note = NULL, note_at = NULL",
                arrayOf<Any>(key),
            )
        } else {
            db.writableDatabase.execSQL(
                "INSERT INTO mark(key, note, note_at) VALUES(?, ?, ?) ON CONFLICT(key) DO UPDATE SET note = excluded.note, note_at = excluded.note_at",
                arrayOf<Any>(key, clean, day),
            )
        }
    }

    fun hues(): Map<String, HueInfo> = buildMap {
        db.readableDatabase.rawQuery("SELECT key, hue, sat, light FROM photo_hue", null).use {
            while (it.moveToNext()) put(it.getString(0), HueInfo(it.getFloat(1), it.getFloat(2), it.getFloat(3)))
        }
    }

    fun saveHues(map: Map<String, HueInfo>) = transaction {
        map.forEach { (key, info) ->
            db.writableDatabase.execSQL(
                "INSERT OR REPLACE INTO photo_hue(key, hue, sat, light) VALUES(?, ?, ?, ?)",
                arrayOf<Any>(key, info.hue, info.sat, info.light),
            )
        }
    }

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

    /** Landing tab on launch: "today" (default) or "feed". */
    var startTab: String
        get() = prefs.getString("startTab", "today") ?: "today"
        set(v) = prefs.edit { putString("startTab", v) }

    /** Whether Feed videos start with audio unmuted. */
    var feedSound: Boolean
        get() = prefs.getBoolean("feedSound", false)
        set(v) = prefs.edit { putBoolean("feedSound", v) }

    /** Enables accelerometer shake-to-develop & gyroscope 3D tilt parallax/shimmer. */
    var motionEffects: Boolean
        get() = prefs.getBoolean("motionEffects", true)
        set(v) = prefs.edit { putBoolean("motionEffects", v) }

    /** Opt-in: shaking the phone on Today deals another edition. */
    var shakeToShuffle: Boolean
        get() = prefs.getBoolean("shakeToShuffle", false)
        set(v) = prefs.edit { putBoolean("shakeToShuffle", v) }

    /** Editions already used, newest first. */
    var recentEditions: List<Edition>
        get() = prefs.getString("recent", "").orEmpty().split(",").mapNotNull { n -> Edition.entries.find { it.name == n } }
        set(v) = prefs.edit { putString("recent", v.take(18).joinToString(",") { it.name }) }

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
        val items = when (edition) {
            Edition.THEN_NOW -> slots.chunked(2).filter { it.size == 2 && null !in it }.flatten().filterNotNull()
            else -> slots.filterNotNull()
        }
        val minNeeded = when (edition) {
            Edition.BRACKET, Edition.BOOTH -> 4
            Edition.COLOR_MATCH -> 3
            else -> 1
        }
        if (items.size < minNeeded) null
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
