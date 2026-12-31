package app.ourdays.memories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourdays.memories.AppModel
import app.ourdays.memories.R
import app.ourdays.memories.Viewing
import app.ourdays.memories.data.Media

@Composable
fun Viewer(viewing: Viewing, model: AppModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val items = viewing.items.filter { (it.key in model.hidden) == viewing.hiddenOnes }
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val pager = rememberPagerState(viewing.start.coerceIn(items.indices)) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var editingNote by remember { mutableStateOf<Media?>(null) }
    var sharing by remember { mutableStateOf<Media?>(null) }
    val current = items[pager.currentPage.coerceIn(items.indices)]
    val currentNote = model.notes[current.key]

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { items.getOrNull(it)?.key ?: it }, pageSpacing = 16.dp) { page ->
            val m = items.getOrNull(page) ?: return@HorizontalPager
            if (m.isVideo) {
                Box(Modifier.fillMaxSize()) {
                    Photo(m, Modifier.fillMaxSize(), ContentScale.Fit, Alignment.Center)
                    if (page == pager.settledPage) {
                        VideoBox(m.uri, true, Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 56.dp), sound = true, controls = true)
                    }
                }
            } else {
                ZoomPhoto(m, page == pager.settledPage) { chrome = !chrome }
            }
        }
        AnimatedVisibility(chrome || current.isVideo, Modifier.align(Alignment.TopCenter), fadeIn(), fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(TopShade).statusBarsPadding().padding(4.dp, 8.dp, 20.dp, 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(R.drawable.ic_back, "Back", tint = Color.White, onClick = onClose)
                Spacer(Modifier.weight(1f))
                DateStamp(current)
            }
        }
        AnimatedVisibility(chrome || current.isVideo, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut()) {
            Column(Modifier.fillMaxWidth().background(BottomShade).navigationBarsPadding()) {
                if (!currentNote.isNullOrBlank()) {
                    Box(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Paper.copy(alpha = 0.92f))
                            .clickable { editingNote = current }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(currentNote, color = Pencil, fontFamily = Hand, fontSize = 25.sp, lineHeight = 27.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(8.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    HeartButton(current.key in model.favourites) { model.toggleFavourite(current) }
                    RoundButton(
                        R.drawable.ic_note,
                        if (currentNote.isNullOrBlank()) "Add note" else "Edit note",
                        tint = if (currentNote.isNullOrBlank()) Color.White else LocalDye.current.accent,
                    ) { editingNote = current }
                    if (!viewing.hiddenOnes) {
                        RoundButton(R.drawable.ic_share, "Share keepsake card", tint = Color.White) { sharing = current }
                        RoundButton(R.drawable.ic_day, "Open that day", tint = Color.White) { model.openOuting(current) }
                    }
                    Spacer(Modifier.weight(1f))
                    val away = viewing.hiddenOnes
                    TextButton({ model.setHidden(current, !away) }) {
                        Text(if (away) "Show again" else "Hide", color = Color.White)
                    }
                }
            }
        }
    }

    editingNote?.let { m ->
        NoteEditorSheet(
            media = m,
            existing = model.notes[m.key].orEmpty(),
            onSave = { model.saveNote(m, it) },
            onDismiss = { editingNote = null },
        )
    }
    sharing?.let { m ->
        ShareCardSheet(media = m, note = model.notes[m.key], onDismiss = { sharing = null })
    }
}

@Composable
private fun ZoomPhoto(m: Media, settled: Boolean, onTap: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(settled) { if (!settled) { zoom = 1f; shift = Offset.Zero } }
    fun limit(o: Offset, size: IntSize): Offset {
        val x = size.width * (zoom - 1) / 2
        val y = size.height * (zoom - 1) / 2
        return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y))
    }
    Photo(
        m,
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { p ->
                        if (zoom > 1f) {
                            zoom = 1f
                            shift = Offset.Zero
                        } else {
                            zoom = 2.5f
                            shift = limit((Offset(size.width / 2f, size.height / 2f) - p) * 1.5f, size)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        // One finger on an unzoomed photo belongs to the pager.
                        if (event.changes.size > 1 || zoom > 1f) {
                            zoom = (zoom * event.calculateZoom()).coerceIn(1f, 5f)
                            shift = limit(shift + event.calculatePan(), size)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = shift.x; translationY = shift.y },
        ContentScale.Fit, Alignment.Center, detail = 2600,
    )
}
