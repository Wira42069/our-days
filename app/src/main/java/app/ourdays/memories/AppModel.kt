package app.ourdays.memories

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ourdays.memories.daily.DailyReceiver
import app.ourdays.memories.daily.MemoryWidget
import app.ourdays.memories.data.Access
import app.ourdays.memories.data.Album
import app.ourdays.memories.data.Edition
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** An open full-screen view over [items], starting at [start]. */
class Viewing(val items: List<Media>, val start: Int, val hiddenOnes: Boolean = false)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val our = app.ourDays
    val store = our.store
    val gallery = our.gallery

    var ready by mutableStateOf(false)
        private set
    var access by mutableStateOf(gallery.access())
        private set
    var chosen by mutableStateOf(store.albums)
        private set
    var albums by mutableStateOf<List<Album>?>(null)
        private set
    var favourites by mutableStateOf<Set<String>>(emptySet())
        private set
    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set
    var issue by mutableStateOf<Issue?>(null)
        private set
    var viewing by mutableStateOf<Viewing?>(null)
    private var all by mutableStateOf<List<Media>>(emptyList())

    val pool by derivedStateOf { all.filter { it.key !in hidden } }
    val hiddenMedia by derivedStateOf { all.filter { it.key in hidden } }

    private var loading: Job? = null
    private var listing: Job? = null
    private var wantedKey: String? = null

    private val watcher = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh(settle = 800)
    }

    init {
        app.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, watcher)
        app.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, watcher)
    }

    override fun onCleared() = getApplication<Application>().contentResolver.unregisterContentObserver(watcher)

    /** Re-reads the gallery. Also rolls over to a new edition when the date has changed. */
    fun refresh(settle: Long = 0) {
        loading?.cancel()
        loading = viewModelScope.launch {
            delay(settle)
            access = gallery.access()
            val (media, loved, away) = withContext(Dispatchers.IO) {
                Triple(gallery.load(store.albums), store.favourites(), store.hidden())
            }
            all = media
            favourites = loved
            hidden = away
            val today = LocalDate.now().toEpochDay()
            if (issue?.day != today || issue?.items?.any { it !in media } == true) {
                show(withContext(Dispatchers.IO) { our.daily.issue(pool) })
            }
            ready = true
            if (albums != null) loadAlbums()
            wantedKey?.let { open(it) }
        }
    }

    /**
     * Lists the albums. Right after access is granted the gallery can still answer as if it were not,
     * so an empty answer is checked again for a few seconds before it is believed.
     */
    fun loadAlbums() {
        listing?.cancel()
        listing = viewModelScope.launch {
            var found = withContext(Dispatchers.IO) { gallery.albums() }
            for (pause in listOf(300L, 700L, 1_500L, 3_000L)) {
                if (found.isNotEmpty() || access == Access.NONE) break
                delay(pause)
                found = withContext(Dispatchers.IO) { gallery.albums() }
            }
            albums = found
        }
    }

    fun choose(ids: Set<Long>) {
        store.albums = ids
        chosen = ids
        issue = null
        ready = false
        refresh()
    }

    fun another(edition: Edition? = null) {
        viewModelScope.launch { show(withContext(Dispatchers.IO) { our.daily.another(pool, edition) }) }
    }

    private fun show(next: Issue?) {
        issue = next
        if (next != null) our.scope.launch { store.markSeen(next.items.map { it.key }, next.day) }
    }

    fun toggleFavourite(m: Media) {
        val on = m.key !in favourites
        favourites = if (on) favourites + m.key else favourites - m.key
        our.scope.launch { store.setFavourite(m.key, on) }
    }

    fun setHidden(m: Media, on: Boolean) {
        hidden = if (on) hidden + m.key else hidden - m.key
        issue = issue?.let { i ->
            // A then-and-now pair makes no sense with one half gone, so start over in that case.
            val rest = if (on) i.items - m else i.items
            if (rest.isEmpty() || (i.edition == Edition.THEN_NOW && rest.size != i.items.size)) null else i.copy(items = rest)
        }
        our.scope.launch {
            store.setHidden(m.key, on)
            withContext(Dispatchers.Main) { if (issue == null) refresh() }
        }
    }

    /** Opens one memory by key, as the widget asks for. */
    fun open(key: String) {
        val at = pool.indexOfFirst { it.key == key }
        if (at >= 0) viewing = Viewing(pool, at)
        wantedKey = if (at < 0 && !ready) key else null
    }

    fun remindersChanged() = DailyReceiver.schedule(getApplication())

    fun refreshWidgets() {
        our.scope.launch { MemoryWidget.refresh(getApplication()) }
    }
}
