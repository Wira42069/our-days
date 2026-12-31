package app.ourdays.memories.data

import java.time.LocalDate
import kotlin.random.Random

/** The one place that decides what today is, so the app, widget and notification agree. */
class Daily(private val store: Store, private val gallery: Gallery) {

    fun pool(): List<Media> {
        val hidden = store.hidden()
        return gallery.load(store.albums).filter { it.key !in hidden }
    }

    fun picker(pool: List<Media>, seed: Long, today: LocalDate = LocalDate.now()): Picker = Picker(
        today = today,
        pool = pool,
        seen = store.seen(),
        favourites = store.favourites(),
        random = Random(seed),
        notes = store.notes(),
        hues = store.hues(),
    )

    @Synchronized
    fun issue(pool: List<Media>, today: LocalDate = LocalDate.now()): Issue? {
        if (pool.isEmpty()) return null
        return store.loadIssue(today.toEpochDay(), pool) ?: create(pool, today, turn = 0, forced = null)
    }

    /** A different edition for the same day. */
    @Synchronized
    fun another(pool: List<Media>, forced: Edition? = null, today: LocalDate = LocalDate.now()): Issue? {
        if (pool.isEmpty()) return null
        val turn = (store.loadIssue(today.toEpochDay(), pool)?.turn ?: 0) + 1
        return create(pool, today, turn, forced)
    }

    private fun create(pool: List<Media>, today: LocalDate, turn: Int, forced: Edition?): Issue {
        val picker = picker(pool, today.toEpochDay() * 1000 + turn, today)
        val special = Picker.special(today, store.name, store.birthday, store.together).takeIf { turn == 0 }
        val recent = store.recentEditions
        val edition = when {
            forced != null && forced in picker.feasible() -> forced
            special != null -> if (Edition.REEL in picker.feasible()) Edition.REEL else Edition.STORY
            else -> picker.chooseEdition(recent)
        }
        return picker.issue(edition, turn, special).also {
            store.saveIssue(it)
            store.recentEditions = listOf(edition) + recent
        }
    }

    @Synchronized
    fun widgetSet(pool: List<Media>, today: LocalDate = LocalDate.now()): List<Media> {
        val day = today.toEpochDay()
        store.loadWidgetSet(day, pool).ifEmpty { null }?.let { return it }
        val favourites = store.favourites()
        val from = if (store.widgetFavouritesOnly) pool.filter { it.key in favourites }.ifEmpty { pool } else pool
        return Picker(today, from, store.seen(), favourites, Random(day), notes = store.notes()).widgetSet(8)
            .also { store.saveWidgetSet(day, it) }
    }
}
