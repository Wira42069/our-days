package app.ourdays.memories.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourdays.memories.AppModel
import app.ourdays.memories.R
import app.ourdays.memories.Viewing
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.FeedEntry
import app.ourdays.memories.data.FeedFilter
import app.ourdays.memories.data.Media
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private data class HeartBurst(val id: Long, val origin: Offset, val driftX: Float, val tilt: Float, val scale: Float)

@Composable
fun FeedScreen(
    model: AppModel,
    active: Boolean,
    insets: PaddingValues,
    onActiveMedia: (Media?) -> Unit,
    onClearViewChanged: (Boolean) -> Unit,
) {
    val entries = model.feedEntries
    var clearView by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Media?>(null) }
    var sharing by remember { mutableStateOf<Media?>(null) }
    var lastHidden by remember { mutableStateOf<Media?>(null) }

    LaunchedEffect(clearView) { onClearViewChanged(clearView) }
    LaunchedEffect(lastHidden) {
        if (lastHidden != null) {
            delay(4000)
            lastHidden = null
        }
    }

    val availableFilters = remember(model.pool, model.favourites, model.notes) {
        buildList {
            add(FeedFilter.FOR_YOU)
            if (model.favourites.isNotEmpty()) add(FeedFilter.LOVED)
            if (model.pool.any { it.isVideo }) add(FeedFilter.CLIPS)
            if (model.notes.isNotEmpty()) add(FeedFilter.NOTED)
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Nothing in ${model.feedFilter.label} yet", style = MaterialTheme.typography.headlineSmall)
                    if (model.feedFilter != FeedFilter.FOR_YOU) {
                        MainButton("Back to For You") { model.resetFeed(FeedFilter.FOR_YOU) }
                    }
                }
            }
        } else {
            key(model.feedFilter) {
                val pager = rememberPagerState { entries.size }
                val currentEntry = entries.getOrNull(pager.settledPage.coerceIn(entries.indices))

                LaunchedEffect(currentEntry?.id) {
                    onActiveMedia(currentEntry?.dyeMedia)
                    if (currentEntry is FeedEntry.Memory) model.markViewed(currentEntry.media)
                }
                LaunchedEffect(pager.currentPage, entries.size) {
                    if (pager.currentPage >= entries.size - 5) model.loadMoreFeed()
                }
                val aheadMedia = remember(entries) { entries.map { it.dyeMedia } }
                LoadAhead(aheadMedia, pager.currentPage)

                VerticalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    key = { idx -> entries.getOrNull(idx)?.id ?: idx },
                ) { page ->
                    val entry = entries.getOrNull(page) ?: return@VerticalPager
                    val pageActive = active && page == pager.settledPage
                    when (entry) {
                        is FeedEntry.Memory -> FeedMemoryPage(
                            entry = entry,
                            active = pageActive,
                            sound = model.feedSound,
                            loved = entry.media.key in model.favourites,
                            note = model.notes[entry.media.key],
                            clearView = clearView,
                            insets = insets,
                            onClearView = { clearView = it },
                            onToggleHeart = { model.toggleFavourite(entry.media) },
                            onDoubleTapHeart = { model.ensureFavourite(entry.media) },
                            onToggleSound = { model.setFeedSoundOn(!model.feedSound) },
                            onEditNote = { editingNote = entry.media },
                            onThatDay = { model.openOuting(entry.media) },
                            onShare = { sharing = entry.media },
                            onHide = {
                                lastHidden = entry.media
                                model.setHidden(entry.media, true)
                            },
                        )

                        is FeedEntry.ColorTwin -> FeedColorTwinPage(
                            entry = entry,
                            insets = insets,
                            onOpen = { m -> model.viewing = Viewing(listOf(entry.first, entry.second), if (m.key == entry.first.key) 0 else 1) },
                        )

                        is FeedEntry.ThenNowMini -> FeedThenNowMiniPage(
                            entry = entry,
                            insets = insets,
                            onOpen = { m -> model.viewing = Viewing(listOf(entry.then, entry.now), if (m.key == entry.then.key) 0 else 1) },
                        )

                        is FeedEntry.ResurfacedNote -> FeedResurfacedNotePage(
                            entry = entry,
                            insets = insets,
                            onOpen = { model.viewing = Viewing(listOf(entry.media), 0) },
                            onEditNote = { editingNote = entry.media },
                        )

                        is FeedEntry.FlashbackDuel -> FeedFlashbackDuelPage(
                            entry = entry,
                            insets = insets,
                            onOpen = { m -> model.viewing = Viewing(listOf(entry.first, entry.second), if (m.key == entry.first.key) 0 else 1) },
                        )

                        is FeedEntry.EraCollage -> FeedEraCollagePage(
                            entry = entry,
                            insets = insets,
                            onOpenDay = { model.openOuting(entry.items.first()) },
                            onOpenSingle = { m -> model.viewing = Viewing(entry.items, entry.items.indexOf(m).coerceAtLeast(0)) },
                        )
                    }
                }
            }
        }

        // Top TikTok-style vibe filter bar.
        AnimatedVisibility(
            visible = !clearView,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                    .padding(top = insets.calculateTopPadding() + 8.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                availableFilters.forEach { f ->
                    val on = model.feedFilter == f
                    Text(
                        f.label,
                        Modifier.clip(CircleShape)
                            .background(if (on) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                            .clickable { if (!on) model.resetFeed(f) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        color = if (on) Color.White else Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }

        // Undo snackbar pill after hiding an item in Feed.
        AnimatedVisibility(
            visible = lastHidden != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = insets.calculateBottomPadding() + 18.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            val hiddenItem = lastHidden
            Row(
                Modifier.clip(CircleShape).background(LocalDye.current.raised).padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Memory hidden", style = MaterialTheme.typography.bodyMedium)
                TextButton({
                    if (hiddenItem != null) model.setHidden(hiddenItem, false)
                    lastHidden = null
                }) { Text("Undo") }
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
private fun FeedMemoryPage(
    entry: FeedEntry.Memory,
    active: Boolean,
    sound: Boolean,
    loved: Boolean,
    note: String?,
    clearView: Boolean,
    insets: PaddingValues,
    onClearView: (Boolean) -> Unit,
    onToggleHeart: () -> Unit,
    onDoubleTapHeart: () -> Unit,
    onToggleSound: () -> Unit,
    onEditNote: () -> Unit,
    onThatDay: () -> Unit,
    onShare: () -> Unit,
    onHide: () -> Unit,
) {
    val media = entry.media
    val haptics = LocalHapticFeedback.current
    var paused by remember(entry.id) { mutableStateOf(false) }
    val bursts = remember(entry.id) { mutableStateListOf<HeartBurst>() }
    var nextBurstId by remember(entry.id) { mutableLongStateOf(0L) }
    val zoom = remember(entry.id) { Animatable(1f) }
    LaunchedEffect(entry.id, active) {
        if (!media.isVideo && active) {
            zoom.snapTo(1f)
            zoom.animateTo(1.09f, tween(9500, easing = LinearEasing))
        }
    }

    val upright = media.aspect < 0.85f
    val cardGround = rememberDye(media)?.ground ?: LocalDye.current.ground

    Box(Modifier.fillMaxSize().background(cardGround)) {
        if (!upright) AmbientAura(intensity = 0.25f)

        // Full-bleed media canvas.
        Box(
            Modifier.fillMaxSize().pointerInput(entry.id, media.isVideo) {
                var heldInClear = false
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        if (heldInClear) {
                            heldInClear = false
                            onClearView(false)
                        }
                    },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        heldInClear = true
                        onClearView(true)
                    },
                    onTap = {
                        if (media.isVideo) paused = !paused
                    },
                    onDoubleTap = { pos ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDoubleTapHeart()
                        val rng = Random(System.nanoTime())
                        repeat(3) { i ->
                            bursts += HeartBurst(
                                id = ++nextBurstId,
                                origin = pos + Offset((i - 1) * 26f, -i * 12f),
                                driftX = (rng.nextFloat() - 0.5f) * 90f,
                                tilt = (rng.nextFloat() - 0.5f) * 34f,
                                scale = if (i == 1) 1.15f else 0.78f + rng.nextFloat() * 0.25f,
                            )
                        }
                    },
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            if (media.isVideo) {
                Photo(media, Modifier.fillMaxSize(), if (upright) ContentScale.Crop else ContentScale.Fit, Alignment.Center, FULL)
                if (active) {
                    VideoBox(media.uri, playing = !paused && !clearView, Modifier.fillMaxSize(), sound = sound, crop = upright)
                }
                if (paused && !clearView) PlayMark(Modifier.align(Alignment.Center), 80.dp)
            } else {
                Photo(
                    media,
                    Modifier.fillMaxSize().graphicsLayer {
                        if (upright) {
                            scaleX = zoom.value
                            scaleY = zoom.value
                        }
                    },
                    if (upright) ContentScale.Crop else ContentScale.Fit,
                    if (upright) UpperCentre else Alignment.Center,
                    FULL,
                )
            }
        }

        // Floating spring heart bursts from double-tap anywhere.
        bursts.toList().forEach { burst ->
            key(burst.id) {
                FloatingHeart(burst) { bursts.removeAll { it.id == burst.id } }
            }
        }

        // Bottom gradient + metadata + TikTok vertical right rail.
        AnimatedVisibility(
            visible = !clearView,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                    .padding(start = 18.dp, end = 10.dp, top = 56.dp, bottom = insets.calculateBottomPadding() + 14.dp),
            ) {
                // Bottom-left memory caption & handwritten note.
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth(0.78f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!note.isNullOrBlank()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp))
                                .background(Paper.copy(alpha = 0.92f))
                                .clickable(onClick = onEditNote)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(note, color = Pencil, fontFamily = Hand, fontSize = 24.sp, lineHeight = 25.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    DateStamp(media, height = 18.dp)
                    Text(
                        Dates.ago(media.date(), LocalDate.now()),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    val dt = media.dateTime()
                    val moodTime = listOfNotNull(Dates.timeOfDayLabel(dt), Dates.weekday(dt.toLocalDate())).joinToString(" · ")
                    Text(
                        "$moodTime · ${Dates.shortDate(media.date())}",
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                // Right-side vertical TikTok action rail.
                Column(
                    Modifier.align(Alignment.BottomEnd),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val heartScale by animateFloatAsState(
                        if (loved) 1.15f else 1f,
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "heartPop",
                    )
                    RailAction(
                        icon = if (loved) R.drawable.ic_heart else R.drawable.ic_heart_outline,
                        label = if (loved) "Liked" else "Like",
                        tint = if (loved) Color(0xFFFF7FA8) else Color.White,
                        iconScale = heartScale,
                        onClick = onToggleHeart,
                    )
                    RailAction(
                        icon = R.drawable.ic_note,
                        label = if (note.isNullOrBlank()) "Note" else "Noted",
                        tint = if (note.isNullOrBlank()) Color.White else LocalDye.current.accent,
                        badge = if (note.isNullOrBlank()) null else "●",
                        onClick = onEditNote,
                    )
                    if (media.isVideo) {
                        RailAction(
                            icon = if (sound) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
                            label = if (sound) "Sound" else "Muted",
                            onClick = onToggleSound,
                        )
                    }
                    if (entry.outingCount > 1) {
                        RailAction(
                            icon = R.drawable.ic_day,
                            label = "That day",
                            badge = entry.outingCount.toString(),
                            onClick = onThatDay,
                        )
                    }
                    RailAction(
                        icon = R.drawable.ic_share,
                        label = "Card",
                        onClick = onShare,
                    )
                    RailAction(
                        icon = R.drawable.ic_hide,
                        label = "Hide",
                        tint = Color.White.copy(alpha = 0.78f),
                        onClick = onHide,
                    )
                }
            }
        }
    }
}

@Composable
private fun RailAction(
    @DrawableRes icon: Int,
    label: String,
    tint: Color = Color.White,
    badge: String? = null,
    iconScale: Float = 1f,
    onClick: () -> Unit,
) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).background(Color.Black.copy(alpha = 0.34f), CircleShape),
            Alignment.Center,
        ) {
            Icon(
                painterResource(icon),
                contentDescription = label,
                modifier = Modifier.size(24.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                tint = tint,
            )
            if (badge != null) {
                Text(
                    badge,
                    Modifier.align(Alignment.TopEnd).clip(CircleShape)
                        .background(LocalDye.current.accent).padding(horizontal = 5.dp, vertical = 1.dp),
                    color = LocalDye.current.ground,
                    fontSize = 10.sp,
                )
            }
        }
        Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
    }
}

@Composable
private fun FloatingHeart(burst: HeartBurst, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
        onDone()
    }
    val p = progress.value
    val scale = burst.scale * if (p < 0.25f) (p / 0.25f) * 1.25f else 1.25f - (p - 0.25f) * 0.35f
    val alpha = if (p < 0.55f) 1f else (1f - (p - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val rise = with(density) { 150.dp.toPx() } * p
    val sizePx = with(density) { 88.dp.toPx() }
    Icon(
        painterResource(R.drawable.ic_heart),
        contentDescription = null,
        modifier = Modifier
            .offset {
                IntOffset(
                    (burst.origin.x - sizePx / 2f + burst.driftX * p).roundToInt(),
                    (burst.origin.y - sizePx / 2f - rise).roundToInt(),
                )
            }
            .size(88.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = burst.tilt
                this.alpha = alpha
            },
        tint = Color(0xFFFF7FA8),
    )
}

/** Interlude 1: Two memories from different dates sharing a dominant colour mood. */
@Composable
private fun FeedColorTwinPage(entry: FeedEntry.ColorTwin, insets: PaddingValues, onOpen: (Media) -> Unit) {
    val dye = LocalDye.current
    val gap = Dates.span(
        minOf(entry.first.date(), entry.second.date()),
        maxOf(entry.first.date(), entry.second.date()),
    )
    Box(Modifier.fillMaxSize().background(dye.ground)) {
        AmbientAura(intensity = 0.38f)
        Column(
            Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.clip(CircleShape).background(dye.raised).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(entry.mood.swatchHex)))
                Text("COLOR TWINS · ${entry.mood.label.uppercase()}", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(12.dp))
            Text("Same light, $gap apart", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(entry.first to -3f, entry.second to 3f).forEach { (m, tilt) ->
                    Column(
                        Modifier.weight(1f).rotate(tilt).shadow(8.dp, RoundedCornerShape(10.dp))
                            .background(Paper, RoundedCornerShape(10.dp))
                            .clickable { onOpen(m) }
                            .padding(8.dp),
                    ) {
                        Photo(m, Modifier.fillMaxWidth().aspectRatio(0.82f).clip(RoundedCornerShape(6.dp)))
                        Text(
                            Dates.shortDate(m.date()),
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            color = Pencil, fontFamily = Hand, fontSize = 23.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Swipe up to keep drifting", color = dye.ink.copy(alpha = 0.65f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Interlude 2: Quick interactive Then & Now tap-to-flip card inside the vertical stream. */
@Composable
private fun FeedThenNowMiniPage(entry: FeedEntry.ThenNowMini, insets: PaddingValues, onOpen: (Media) -> Unit) {
    var showNow by remember(entry.id) { mutableStateOf(false) }
    val dye = LocalDye.current
    val shown = if (showNow) entry.now else entry.then
    val gap = Dates.span(entry.then.date(), entry.now.date())
    Box(Modifier.fillMaxSize().background(dye.ground)) {
        AmbientAura(intensity = 0.34f)
        Column(
            Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("THEN & NOW · $gap APART", color = dye.accent, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Text(if (showNow) "Now" else "Then", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(0.85f)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { showNow = !showNow },
            ) {
                Crossfade(showNow, animationSpec = tween(420), label = "tnMini") { isNow ->
                    val m = if (isNow) entry.now else entry.then
                    Photo(m, Modifier.fillMaxSize())
                }
                DateStamp(shown, Modifier.align(Alignment.BottomEnd).padding(18.dp), 22.dp)
                Box(
                    Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("Tap photo to switch", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(14.dp))
            TextButton({ onOpen(shown) }) { Text("Open full size") }
        }
    }
}

/** Interlude 3: Resurfaced handwritten note letter card. */
@Composable
private fun FeedResurfacedNotePage(
    entry: FeedEntry.ResurfacedNote,
    insets: PaddingValues,
    onOpen: () -> Unit,
    onEditNote: () -> Unit,
) {
    val dye = LocalDye.current
    Box(Modifier.fillMaxSize().background(dye.ground)) {
        AmbientAura(intensity = 0.35f)
        Column(
            Modifier.fillMaxSize().padding(insets).padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("A NOTE YOU LEFT", color = dye.accent, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().rotate(-1.5f).shadow(12.dp, RoundedCornerShape(14.dp))
                    .background(Paper, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpen)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Photo(entry.media, Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(8.dp)))
                Spacer(Modifier.height(14.dp))
                Text(
                    "\"${entry.note}\"",
                    color = Pencil,
                    fontFamily = Hand,
                    fontSize = 32.sp,
                    lineHeight = 34.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(Dates.long(entry.media.date()), color = Pencil.copy(alpha = 0.65f), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(14.dp))
            TextButton(onClick = onEditNote) { Text("Edit note") }
        }
    }
}

/** Interlude 4: Inline "Which came first?" Flashback Duel mini-game inside the TikTok feed! */
@Composable
private fun FeedFlashbackDuelPage(entry: FeedEntry.FlashbackDuel, insets: PaddingValues, onOpen: (Media) -> Unit) {
    val dye = LocalDye.current
    val haptics = LocalHapticFeedback.current
    var picked by remember(entry.id) { mutableStateOf<Int?>(null) }
    val olderIndex = if (entry.first.takenAt <= entry.second.takenAt) 0 else 1
    val daysGap = abs(ChronoUnit.DAYS.between(entry.first.date(), entry.second.date()))

    Box(Modifier.fillMaxSize().background(dye.ground)) {
        AmbientAura(intensity = 0.32f)
        Column(
            Modifier.fillMaxSize().padding(insets).padding(horizontal = 18.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("FLASHBACK DUEL", color = dye.accent, style = MaterialTheme.typography.labelLarge)
            Text(
                when (picked) {
                    null -> "Which moment came first?"
                    olderIndex -> "Spot on! ${Dates.count(daysGap.toInt(), "day")} earlier."
                    else -> "Other way around — ${Dates.count(daysGap.toInt(), "day")} apart."
                },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            listOf(entry.first, entry.second).forEachIndexed { idx, m ->
                val isWinner = picked != null && idx == olderIndex
                val isWrong = picked == idx && idx != olderIndex
                Box(
                    Modifier.fillMaxWidth().weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .then(if (isWinner) Modifier.border(3.dp, dye.accent, RoundedCornerShape(20.dp)) else Modifier)
                        .clickable {
                            if (picked == null) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                picked = idx
                            } else {
                                onOpen(m)
                            }
                        },
                ) {
                    Photo(m, Modifier.fillMaxSize().graphicsLayer { alpha = if (isWrong) 0.55f else 1f })
                    if (picked != null) {
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(14.dp).clip(CircleShape)
                                .background(if (isWinner) dye.accent else Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                if (isWinner) "Earlier · ${Dates.shortDate(m.date())}" else Dates.shortDate(m.date()),
                                color = if (isWinner) dye.ground else Color.White,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Interlude 5: On This Era 3-photo kinetic collage burst with 1-tap jump into that whole day. */
@Composable
private fun FeedEraCollagePage(
    entry: FeedEntry.EraCollage,
    insets: PaddingValues,
    onOpenDay: () -> Unit,
    onOpenSingle: (Media) -> Unit,
) {
    val dye = LocalDye.current
    Box(Modifier.fillMaxSize().background(dye.ground)) {
        AmbientAura(intensity = 0.34f)
        Column(
            Modifier.fillMaxSize().padding(insets).padding(horizontal = 18.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("FROM ONE AFTERNOON", color = dye.accent, style = MaterialTheme.typography.labelLarge)
            Text(entry.dateLabel, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (entry.items.isNotEmpty()) {
                Photo(
                    entry.items[0],
                    Modifier.fillMaxWidth().weight(1.1f).clip(RoundedCornerShape(20.dp)).clickable { onOpenSingle(entry.items[0]) },
                )
            }
            if (entry.items.size > 1) {
                Row(Modifier.fillMaxWidth().weight(0.9f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    entry.items.drop(1).take(2).forEach { m ->
                        Photo(m, Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(18.dp)).clickable { onOpenSingle(m) })
                    }
                }
            }
            MainButton("Step into that day", onClick = onOpenDay)
        }
    }
}
