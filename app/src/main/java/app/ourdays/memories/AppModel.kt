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
import app.ourdays.memories.data.FeedEntry
import app.ourdays.memories.data.FeedFilter
import app.ourdays.memories.data.HueInfo
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import app.ourdays.memories.data.Picker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.random.Random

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
    var notes by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var hues by mutableStateOf<Map<String, HueInfo>>(emptyMap())
        private set
    var issue by mutableStateOf<Issue?>(null)
        private set
    var viewing by mutableStateOf<Viewing?>(null)
    var feedSound by mutableStateOf(store.feedSound)
        private set
    var motionEffects by mutableStateOf(store.motionEffects)
        private set
    var shakeToShuffle by mutableStateOf(store.shakeToShuffle)
        private set
    var feedFilter by mutableStateOf(FeedFilter.FOR_YOU)
        private set
    var feedEntries by mutableStateOf<List<FeedEntry>>(emptyList())
        private set
    private var feedBatch = 0
    private var feedSeed = System.currentTimeMillis()
    private var all by mutableStateOf<List<Media>>(emptyList())

    val pool by derivedStateOf { all.filter { it.key !in hidden } }
    val hiddenMedia by derivedStateOf { all.filter { it.key in hidden } }
    val feasibleEditions by derivedStateOf {
        val current = pool
        if (current.isEmpty()) emptyList()
        else Picker(LocalDate.now(), current, emptyMap(), favourites, Random(LocalDate.now().toEpochDay()), notes = notes, hues = hues).feasible()
    }

    private var loading: Job? = null
    private var listing: Job? = null
    private var hueJob: Job? = null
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
            val loaded = withContext(Dispatchers.IO) {
                LoadedState(
                    media = gallery.load(store.albums),
                    favourites = store.favourites(),
                    hidden = store.hidden(),
                    notes = store.notes(),
                    hues = store.hues(),
                )
            }
            all = loaded.media
            favourites = loaded.favourites
            hidden = loaded.hidden
            notes = loaded.notes
            hues = loaded.hues
            val today = LocalDate.now().toEpochDay()
            if (issue?.day != today || issue?.items?.any { it !in loaded.media } == true) {
                show(withContext(Dispatchers.IO) { our.daily.issue(pool) })
            }
            if (feedEntries.isEmpty() && pool.isNotEmpty()) {
                resetFeed(feedFilter)
            }
            ready = true
            if (albums != null) loadAlbums()
            wantedKey?.let { open(it) }
            startHueIndexing()
        }
    }

    private data class LoadedState(
        val media: List<Media>,
        val favourites: Set<String>,
        val hidden: Set<String>,
        val notes: Map<String, String>,
        val hues: Map<String, HueInfo>,
    )

    private fun startHueIndexing() {
        val currentPool = pool
        if (currentPool.isEmpty()) return
        hueJob?.cancel()
        hueJob = viewModelScope.launch {
            our.hueIndexer.indexMissing(currentPool) { updated ->
                viewModelScope.launch(Dispatchers.Main) { hues = updated }
            }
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
        feedEntries = emptyList()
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

    fun resetFeed(filter: FeedFilter = feedFilter) {
        feedFilter = filter
        feedBatch = 0
        feedSeed = System.currentTimeMillis()
        val currentPool = pool
        if (currentPool.isEmpty()) {
            feedEntries = emptyList()
            return
        }
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                our.daily.picker(currentPool, feedSeed).feedEntries(filter, batch = 0, count = 24)
            }
            feedEntries = entries
            feedBatch = 1
        }
    }

    fun loadMoreFeed() {
        val currentPool = pool
        if (currentPool.isEmpty()) return
        val existingKeys = feedEntries.filterIsInstance<FeedEntry.Memory>().takeLast(40).map { it.media.key }.toSet()
        val nextBatch = feedBatch++
        val filter = feedFilter
        viewModelScope.launch {
            val more = withContext(Dispatchers.IO) {
                our.daily.picker(currentPool, feedSeed + nextBatch * 31L).feedEntries(filter, nextBatch, count = 20, excludeKeys = existingKeys)
            }
            if (more.isNotEmpty() && feedFilter == filter) {
                feedEntries = feedEntries + more
            }
        }
    }

    fun markViewed(media: Media) {
        val day = LocalDate.now().toEpochDay()
        our.scope.launch { store.markSeen(listOf(media.key), day) }
    }

    fun toggleFavourite(m: Media) {
        val on = m.key !in favourites
        favourites = if (on) favourites + m.key else favourites - m.key
        our.scope.launch { store.setFavourite(m.key, on) }
    }

    fun ensureFavourite(m: Media) {
        if (m.key !in favourites) toggleFavourite(m)
    }

    fun saveNote(m: Media, text: String) {
        val clean = text.trim()
        notes = if (clean.isEmpty()) notes - m.key else notes + (m.key to clean)
        val day = LocalDate.now().toEpochDay()
        our.scope.launch { store.setNote(m.key, clean, day) }
    }

    fun setFeedSoundOn(on: Boolean) {
        feedSound = on
        store.feedSound = on
    }

    fun setMotionEffectsOn(on: Boolean) {
        motionEffects = on
        store.motionEffects = on
    }

    fun setShakeToShuffleOn(on: Boolean) {
        shakeToShuffle = on
        store.shakeToShuffle = on
    }

    fun setHidden(m: Media, on: Boolean) {
        hidden = if (on) hidden + m.key else hidden - m.key
        if (on) {
            feedEntries = feedEntries.filterNot { entry ->
                when (entry) {
                    is FeedEntry.Memory -> entry.media.key == m.key
                    is FeedEntry.ColorTwin -> entry.first.key == m.key || entry.second.key == m.key
                    is FeedEntry.ThenNowMini -> entry.then.key == m.key || entry.now.key == m.key
                    is FeedEntry.ResurfacedNote -> entry.media.key == m.key
                    is FeedEntry.FlashbackDuel -> entry.first.key == m.key || entry.second.key == m.key
                    is FeedEntry.EraCollage -> entry.items.any { it.key == m.key }
                }
            }
        }
        issue = issue?.let { i ->
            val rest = if (on) i.items - m else i.items
            val minNeeded = when (i.edition) {
                Edition.BRACKET, Edition.BOOTH -> 4
                Edition.COLOR_MATCH -> 3
                else -> 1
            }
            if (rest.size < minNeeded || (i.edition == Edition.THEN_NOW && rest.size != i.items.size)) null else i.copy(items = rest)
        }
        our.scope.launch {
            store.setHidden(m.key, on)
            withContext(Dispatchers.Main) { if (issue == null) refresh() }
        }
    }

    /** Opens a full-screen viewer scoped to every memory taken in the same outing as [anchor]. */
    fun openOuting(anchor: Media) {
        val current = pool
        val outing = Picker(LocalDate.now(), current, emptyMap(), favourites, Random(anchor.id), notes = notes, hues = hues).outingFor(anchor)
        val at = outing.indexOfFirst { it.key == anchor.key }.coerceAtLeast(0)
        viewing = Viewing(outing, at)
    }

    /** Jumps to a random day's outing ("Time Machine" button on Timeline). */
    fun openRandomDay() {
        val currentPool = pool
        if (currentPool.isEmpty()) return
        val pick = currentPool[Random.nextInt(currentPool.size)]
        openOuting(pick)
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
