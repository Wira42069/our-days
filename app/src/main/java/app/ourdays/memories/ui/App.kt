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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ourdays.memories.AppModel
import app.ourdays.memories.R
import app.ourdays.memories.Viewing
import app.ourdays.memories.data.Access
import app.ourdays.memories.data.Edition
import app.ourdays.memories.data.Issue

private enum class Over { NONE, SETTINGS, ALBUMS, HIDDEN }

@Composable
fun App(model: AppModel) {
    var target by remember { mutableStateOf(PlainDye) }
    rememberDye(model.issue?.items?.firstOrNull())?.let { d -> LaunchedEffect(d) { target = d } }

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
                else -> Main(model)
            }
        }
    }
}

@Composable
private fun Main(model: AppModel) {
    var timeline by rememberSaveable { mutableStateOf(false) }
    var over by rememberSaveable { mutableStateOf(Over.NONE) }
    val grid = rememberLazyGridState()
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val bar = 68.dp
    val insets = PaddingValues(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + bar)

    BackHandler(timeline) { timeline = false }
    Box(Modifier.fillMaxSize()) {
        val issue = model.issue
        when {
            !model.ready -> Unit
            model.pool.isEmpty() || issue == null -> Empty { over = Over.ALBUMS }
            timeline -> Timeline(model.pool, grid, insets, model.favourites) { model.viewing = Viewing(model.pool, model.pool.indexOf(it)) }
            else -> AnimatedContent(
                issue,
                contentKey = { it.id },
                transitionSpec = { (fadeIn(tween(450, 150)) + scaleIn(tween(600), 0.92f)) togetherWith fadeOut(tween(250)) },
                label = "edition",
            ) { shown ->
                Today(shown, model, shown.id == issue.id && model.viewing == null && over == Over.NONE, insets)
            }
        }
        if (model.ready) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(if (timeline) LocalDye.current.ground else Color.Transparent).padding(bottom = safe.calculateBottomPadding()).height(bar).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab("Today", !timeline) { timeline = false }
            Tab("Timeline", timeline) { timeline = true }
            Spacer(Modifier.weight(1f))
            if (!timeline && issue != null) RoundButton(R.drawable.ic_shuffle, "Show another edition") { model.another() }
            RoundButton(R.drawable.ic_tune, "Settings") { over = Over.SETTINGS }
        }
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
private fun Today(issue: Issue, model: AppModel, active: Boolean, insets: PaddingValues) {
    val open = { m: app.ourdays.memories.data.Media -> model.viewing = Viewing(issue.items, issue.items.indexOf(m)) }
    when (issue.edition) {
        Edition.STORY -> StoryEdition(issue, active, insets, model.favourites) { model.toggleFavourite(it) }
        Edition.REEL -> ReelEdition(issue, active, insets)
        else -> Column(Modifier.fillMaxSize().padding(insets)) {
            Column(Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 16.dp)) {
                Text(issue.headline, style = MaterialTheme.typography.displaySmall)
                if (issue.note.isNotEmpty()) Text(issue.note, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
            }
            Box(Modifier.weight(1f)) {
                when (issue.edition) {
                    Edition.SCRAPBOOK -> ScrapbookEdition(issue, open)
                    Edition.THAT_DAY -> ThatDayEdition(issue, open)
                    Edition.THEN_NOW -> ThenNowEdition(issue)
                    Edition.GUESS -> GuessEdition(issue, model.pool)
                    else -> ScratchEdition(issue)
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
