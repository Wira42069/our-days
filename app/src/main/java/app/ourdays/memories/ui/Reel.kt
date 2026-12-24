package app.ourdays.memories.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media

@Composable
fun ReelEdition(issue: Issue, active: Boolean, insets: PaddingValues) {
    // Counts up forever so that replaying restarts the timer even with a single item.
    var beat by remember(issue.id) { mutableIntStateOf(0) }
    val loaded = remember(issue.id) { mutableStateSetOf<Int>() }
    var paused by remember(issue.id) { mutableStateOf(false) }
    var ended by remember(issue.id) { mutableStateOf(false) }
    val items = issue.items
    fun item(b: Int): Media = items[b % items.size]
    fun length(m: Media) = if (m.isVideo) m.durationMs.coerceIn(1_800, 6_000) else 2_300L
    val running = active && !paused && !ended
    LoadAhead(items, beat % items.size)
    rememberTimer(issue.id to beat, length(item(beat)), running && beat in loaded) {
        if ((beat + 1) % items.size == 0) ended = true else beat++
    }

    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = if (paused) "Play" else "Pause") {
            if (!ended) paused = !paused
        },
    ) {
        AnimatedContent(
            beat,
            transitionSpec = {
                val slide = tween<androidx.compose.ui.unit.IntOffset>(520, easing = FastOutSlowInEasing)
                when (targetState % 4) {
                    0 -> slideInHorizontally(slide) { it } togetherWith slideOutHorizontally(slide) { -it }
                    1 -> (scaleIn(tween(420), 1.35f) + fadeIn(tween(260))) togetherWith fadeOut(tween(420))
                    2 -> slideInVertically(slide) { it } togetherWith slideOutVertically(slide) { -it }
                    else -> (fadeIn(tween(420))) togetherWith (scaleOut(tween(420), 0.8f) + fadeOut(tween(420)))
                }
            },
            label = "reel",
        ) { b -> Stage(item(b), running && b == beat, length(item(b)), b % 2 == 0) { loaded += b } }

        Column(Modifier.fillMaxWidth().background(TopShade).padding(top = insets.calculateTopPadding()).padding(20.dp, 16.dp, 20.dp, 48.dp)) {
            Text(issue.headline, color = Color.White, style = MaterialTheme.typography.displaySmall)
            if (issue.note.isNotEmpty()) Text(issue.note, color = Color.White, style = MaterialTheme.typography.bodyLarge)
        }
        if (paused) PlayMark(Modifier.align(Alignment.Center), 84.dp)
        if (ended) MainButton("Play again", Modifier.align(Alignment.Center)) {
            ended = false
            beat++
        }
        DateStamp(item(beat), Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = insets.calculateBottomPadding() + 22.dp))
    }
}
