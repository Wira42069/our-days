package app.ourdays.memories.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import java.time.LocalDate
import kotlin.math.min

/** Runs from 0 to 1 over [lengthMs] while [running], and can be stopped and continued. */
@Composable
fun rememberTimer(key: Any, lengthMs: Long, running: Boolean, onEnd: () -> Unit): () -> Float {
    var progress by remember(key) { mutableFloatStateOf(0f) }
    LaunchedEffect(key, running) {
        if (!running || progress >= 1f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (progress < 1f) withFrameNanos {
            // A long gap means the app was in the background, so don't count it.
            progress = min(1f, progress + min((it - last) / 1e6f, 100f) / lengthMs)
            last = it
        }
        onEnd()
    }
    return { progress }
}

/** A picture filling the screen when it is upright, or shown whole when it is wide, so nobody is cropped out. */
@Composable
fun Stage(media: Media, playing: Boolean, lengthMs: Long, inward: Boolean, onReady: () -> Unit) {
    val zoom = remember { Animatable(if (inward) 1f else 1.12f) }
    LaunchedEffect(Unit) { zoom.animateTo(if (inward) 1.12f else 1f, tween(lengthMs.toInt() + 900, easing = LinearEasing)) }
    val upright = media.aspect < 0.85f
    val ground = rememberDye(media)?.ground ?: LocalDye.current.ground
    Box(Modifier.fillMaxSize().background(ground), Alignment.Center) {
        val fill = Modifier.fillMaxSize()
        if (media.isVideo) {
            Photo(media, fill, if (upright) ContentScale.Crop else ContentScale.Fit, Alignment.Center, FULL, onReady)
            VideoBox(media.uri, playing, fill, crop = upright)
        } else {
            Photo(
                media,
                fill.graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
                if (upright) ContentScale.Crop else ContentScale.Fit,
                if (upright) UpperCentre else Alignment.Center,
                FULL,
                onReady,
            )
        }
    }
}

val TopShade = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))
val BottomShade = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))

@Composable
fun StoryEdition(issue: Issue, active: Boolean, insets: PaddingValues, favourites: Set<String>, onFavourite: (Media) -> Unit) {
    var at by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    val index = at.coerceIn(issue.items.indices)
    val loaded = remember(issue.id) { mutableStateSetOf<Int>() }
    var held by remember { mutableStateOf(false) }
    val item = issue.items[index]
    fun length(m: Media) = if (m.isVideo) m.durationMs.coerceIn(2_500, 12_000) else 5_000L
    val step = { by: Int -> at = (index + by).coerceIn(issue.items.indices) }
    val progress = rememberTimer(issue.id to index, length(item), active && !held && index in loaded) { step(1) }
    LoadAhead(issue.items, index)

    Box(Modifier.fillMaxSize()) {
        Crossfade(index, animationSpec = tween(500), label = "story") { i ->
            issue.items.getOrNull(i)?.let { Stage(it, active && !held && i == index, length(it), i % 2 == 0) { loaded += i } }
        }
        Box(
            Modifier.fillMaxSize()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Next") { step(1); true },
                        CustomAccessibilityAction("Previous") { step(-1); true },
                    )
                }
                .pointerInput(issue.id, index) {
                    detectTapGestures(
                        onPress = { held = true; tryAwaitRelease(); held = false },
                        onLongPress = {},
                        onTap = { step(if (it.x < size.width * 0.35f) -1 else 1) },
                    )
                },
        )
        Column(Modifier.fillMaxWidth().background(TopShade).padding(top = insets.calculateTopPadding()).padding(20.dp, 12.dp, 20.dp, 48.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                issue.items.indices.forEach { i ->
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f))) {
                        val part = if (i < index) 1f else if (i == index) progress() else 0f
                        Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(Color.White))
                    }
                }
            }
            Text(issue.headline, Modifier.padding(top = 16.dp), Color.White, style = MaterialTheme.typography.displaySmall)
            if (issue.note.isNotEmpty()) Text(issue.note, color = Color.White, style = MaterialTheme.typography.bodyLarge)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(BottomShade)
                .padding(start = 8.dp, end = 24.dp, top = 40.dp, bottom = insets.calculateBottomPadding() + 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeartButton(item.key in favourites) { onFavourite(item) }
            Text(Dates.ago(item.date(), LocalDate.now()), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            DateStamp(item)
        }
    }
}
