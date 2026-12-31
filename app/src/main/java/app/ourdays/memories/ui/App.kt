package app.ourdays.memories.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ourdays.memories.AppModel
import app.ourdays.memories.R
import app.ourdays.memories.Viewing
import app.ourdays.memories.data.Access
import app.ourdays.memories.data.Edition
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media

private enum class Over { NONE, SETTINGS, ALBUMS, HIDDEN }
private enum class MainTab { TODAY, FEED, TIMELINE }

@Composable
fun App(model: AppModel) {
    var target by remember { mutableStateOf(PlainDye) }
    var activeMedia by remember { mutableStateOf<Media?>(null) }
    var moodOverride by remember { mutableStateOf<Dye?>(null) }

    val dyeSource = activeMedia ?: model.issue?.items?.firstOrNull()
    val extracted = rememberDye(dyeSource)
    LaunchedEffect(extracted, moodOverride) {
        moodOverride?.let { target = it } ?: extracted?.let { target = it }
    }

    // Asked from here because the album screen is gone by the time the answer arrives.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        model.store.notify = ok
        model.remindersChanged()
    }
    DayTheme(target) {
        Surface(Modifier.fillMaxSize(), color = LocalDye.current.ground) {
            when {
                model.access == Access.NONE -> Welcome(model)
                model.chosen.isEmpty() -> Albums(model, first = true) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        model.store.notify = true
                        model.remindersChanged()
                    }
                }
                else -> Main(
                    model = model,
                    onActiveMedia = { activeMedia = it },
                    onMoodDye = { moodOverride = it },
                )
            }
        }
    }
}

@Composable
private fun Main(
    model: AppModel,
    onActiveMedia: (Media?) -> Unit,
    onMoodDye: (Dye?) -> Unit,
) {
    val initialTab = remember { if (model.store.startTab == "feed") MainTab.FEED else MainTab.TODAY }
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var over by rememberSaveable { mutableStateOf(Over.NONE) }
    var deckOpen by remember { mutableStateOf(false) }
    var feedClearView by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val haptics = LocalHapticFeedback.current
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val bar = 68.dp
    val insets = PaddingValues(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + bar)

    LaunchedEffect(tab, model.issue?.id) {
        if (tab != MainTab.FEED) {
            feedClearView = false
            onActiveMedia(null)
        }
        if (tab != MainTab.TODAY || model.issue?.edition != Edition.COLOR_MATCH) {
            onMoodDye(null)
        }
    }

    // Opt-in shake-to-shuffle on Today (never interferes with Darkroom's own shake mechanic).
    val canShakeShuffle = model.shakeToShuffle &&
        tab == MainTab.TODAY &&
        model.issue != null &&
        model.issue?.edition != Edition.DARKROOM &&
        model.viewing == null &&
        over == Over.NONE &&
        !deckOpen
    ShakeListener(enabled = canShakeShuffle, threshold = 5.2f, minGapMs = 1800L) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        model.another()
    }

    BackHandler(tab != MainTab.TODAY) { tab = MainTab.TODAY }
    Box(Modifier.fillMaxSize()) {
        val issue = model.issue
        val foreground = model.viewing == null && over == Over.NONE && !deckOpen
        when {
            !model.ready -> Unit
            model.pool.isEmpty() || issue == null -> Empty { over = Over.ALBUMS }
            tab == MainTab.TIMELINE -> Timeline(
                media = model.pool,
                state = grid,
                insets = insets,
                favourites = model.favourites,
                notes = model.notes,
                hues = model.hues,
                together = model.store.together,
                onRandomDay = { model.openRandomDay() },
                onOpen = { list, clicked -> model.viewing = Viewing(list, list.indexOf(clicked).coerceAtLeast(0)) },
            )
            tab == MainTab.FEED -> FeedScreen(
                model = model,
                active = foreground,
                insets = insets,
                onActiveMedia = onActiveMedia,
                onClearViewChanged = { feedClearView = it },
            )
            else -> AnimatedContent(
                issue,
                contentKey = { it.id },
                transitionSpec = { (fadeIn(tween(450, 150)) + scaleIn(tween(600), 0.92f)) togetherWith fadeOut(tween(250)) },
                label = "edition",
            ) { shown ->
                Today(
                    issue = shown,
                    model = model,
                    active = shown.id == issue.id && foreground,
                    insets = insets,
                    onMoodDye = onMoodDye,
                )
            }
        }

        if (model.ready) {
            AnimatedVisibility(
                visible = !(tab == MainTab.FEED && feedClearView),
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(180)),
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (tab == MainTab.TIMELINE) LocalDye.current.ground else Color.Transparent)
                        .padding(bottom = safe.calculateBottomPadding())
                        .height(bar)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Tab("Today", tab == MainTab.TODAY) { tab = MainTab.TODAY }
                    Tab("Feed", tab == MainTab.FEED) { tab = MainTab.FEED }
                    Tab("Timeline", tab == MainTab.TIMELINE) { tab = MainTab.TIMELINE }
                    Spacer(Modifier.weight(1f))
                    if (tab == MainTab.TODAY && issue != null) {
                        RoundButton(R.drawable.ic_deck, "Choose edition") { deckOpen = true }
                        RoundButton(R.drawable.ic_shuffle, "Show another edition") { model.another() }
                    }
                    RoundButton(R.drawable.ic_tune, "Settings") { over = Over.SETTINGS }
                }
            }
        }
    }

    if (deckOpen) {
        EditionDeckSheet(
            current = model.issue?.edition,
            feasible = model.feasibleEditions.toSet(),
            onPick = { e ->
                deckOpen = false
                model.another(e)
            },
            onDismiss = { deckOpen = false },
        )
    }

    Sheet(over == Over.SETTINGS || over == Over.ALBUMS || over == Over.HIDDEN) {
        SettingsScreen(model, onAlbums = { over = Over.ALBUMS }, onHidden = { over = Over.HIDDEN }, onBack = { over = Over.NONE })
    }
    Sheet(over == Over.ALBUMS) { Albums(model, first = false) { over = Over.NONE } }
    Sheet(over == Over.HIDDEN) {
        HiddenScreen(model.hiddenMedia, onOpen = { model.viewing = Viewing(model.hiddenMedia, model.hiddenMedia.indexOf(it), true) }) { over = Over.SETTINGS }
    }
    model.viewing?.let { v -> Viewer(v, model) { model.viewing = null } }
}

@Composable
private fun Sheet(visible: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(
    visible, enter = slideInVertically(tween(300)) { it / 6 } + fadeIn(tween(200)), exit = slideOutVertically(tween(220)) { it / 6 } + fadeOut(tween(180)),
) { Surface(Modifier.fillMaxSize(), color = LocalDye.current.ground, content = content) }

@Composable
private fun Today(
    issue: Issue,
    model: AppModel,
    active: Boolean,
    insets: PaddingValues,
    onMoodDye: (Dye?) -> Unit,
) {
    val open = { m: Media -> model.viewing = Viewing(issue.items, issue.items.indexOf(m).coerceAtLeast(0)) }
    val openFrom = { list: List<Media>, m: Media -> model.viewing = Viewing(list, list.indexOf(m).coerceAtLeast(0)) }
    when (issue.edition) {
        Edition.STORY -> StoryEdition(issue, active, insets, model.favourites) { model.toggleFavourite(it) }
        Edition.REEL -> ReelEdition(issue, active, insets)
        else -> Box(Modifier.fillMaxSize()) {
            AmbientAura(intensity = 0.22f)
            Column(Modifier.fillMaxSize().padding(insets)) {
                Column(Modifier.padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 12.dp)) {
                    Text(issue.headline, style = MaterialTheme.typography.displaySmall)
                    if (issue.note.isNotEmpty()) Text(issue.note, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
                }
                Box(Modifier.weight(1f)) {
                    when (issue.edition) {
                        Edition.SCRAPBOOK -> ScrapbookEdition(issue, open)
                        Edition.THAT_DAY -> ThatDayEdition(issue, open)
                        Edition.THEN_NOW -> ThenNowEdition(issue)
                        Edition.GUESS -> GuessEdition(issue, model.pool)
                        Edition.SCRATCH -> ScratchEdition(issue)
                        Edition.DARKROOM -> DarkroomEdition(issue, model.motionEffects, open)
                        Edition.POSTCARD -> PostcardEdition(
                            issue = issue,
                            favourites = model.favourites,
                            notes = model.notes,
                            onFavourite = { model.toggleFavourite(it) },
                            onSaveNote = { m, txt -> model.saveNote(m, txt) },
                            onOpen = open,
                        )
                        Edition.COLOR_MATCH -> ColorMatchEdition(
                            issue = issue,
                            pool = model.pool,
                            hues = model.hues,
                            onMoodDye = { onMoodDye(it) },
                            onOpen = openFrom,
                        )
                        Edition.BRACKET -> BracketEdition(
                            issue = issue,
                            favourites = model.favourites,
                            notes = model.notes,
                            onFavourite = { model.toggleFavourite(it) },
                            onSaveNote = { m, txt -> model.saveNote(m, txt) },
                            onOpen = open,
                        )
                        Edition.BOOTH -> BoothEdition(
                            issue = issue,
                            motionEnabled = model.motionEffects,
                            onReshuffle = { model.another(Edition.BOOTH) },
                            onOpen = open,
                        )
                        Edition.CONSTELLATION -> ConstellationEdition(issue, model.motionEffects, open)
                        Edition.TIME_MACHINE -> TimeMachineEdition(issue, openFrom)
                        Edition.SPOTLIGHT -> SpotlightEdition(issue, model.motionEffects, open)
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun EditionDeckSheet(
    current: Edition?,
    feasible: Set<Edition>,
    onPick: (Edition) -> Unit,
    onDismiss: () -> Unit,
) {
    val dye = LocalDye.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = dye.ground, contentColor = dye.ink) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text("Choose an edition", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.headlineSmall)
            Text(
                "${feasible.size} of ${Edition.entries.size} ready for your albums",
                Modifier.padding(start = 4.dp, top = 2.dp, bottom = 12.dp),
                color = dye.ink.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().height(420.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(Edition.entries, key = { it.name }) { edition ->
                    val available = edition in feasible
                    val selected = edition == current
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) dye.accent.copy(alpha = 0.22f) else dye.raised.copy(alpha = if (available) 1f else 0.42f))
                            .then(if (selected) Modifier.border(2.dp, dye.accent, RoundedCornerShape(16.dp)) else Modifier)
                            .clickable(enabled = available) { onPick(edition) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            edition.title,
                            color = if (available) dye.ink else dye.ink.copy(alpha = 0.45f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (available) edition.tagline else "Needs more photos",
                            color = if (available) dye.ink.copy(alpha = 0.75f) else dye.ink.copy(alpha = 0.4f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(onAlbums: () -> Unit) = Column(
    Modifier.fillMaxSize().padding(32.dp),
    Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    Text("No photos here yet", style = MaterialTheme.typography.headlineSmall)
    Text("Add photos or videos to the albums you chose, or choose different ones.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    MainButton("Choose albums", onClick = onAlbums)
}
