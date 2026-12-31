package app.ourdays.memories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.ourdays.memories.R
import app.ourdays.memories.data.ColorMood
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.HueInfo
import app.ourdays.memories.data.Media
import java.time.LocalDate
import java.time.YearMonth

private enum class TimelineFilter(val label: String) {
    ALL("All"),
    LOVED("Loved"),
    VIDEOS("Videos"),
    NOTED("Noted"),
}

@Composable
fun Timeline(
    media: List<Media>,
    state: LazyGridState,
    insets: PaddingValues,
    favourites: Set<String>,
    notes: Map<String, String> = emptyMap(),
    hues: Map<String, HueInfo> = emptyMap(),
    together: LocalDate? = null,
    showControls: Boolean = true,
    onRandomDay: (() -> Unit)? = null,
    onOpen: (List<Media>, Media) -> Unit,
) {
    var filter by remember { mutableStateOf(TimelineFilter.ALL) }
    var selectedMood by remember { mutableStateOf<ColorMood?>(null) }
    var statsOpen by remember { mutableStateOf(false) }

    val availableMoods = remember(media, hues) {
        media.mapNotNull { m -> hues[m.key]?.let(ColorMood::classify) }.distinct()
    }

    val filtered = remember(media, filter, selectedMood, favourites, notes, hues) {
        media.filter { m ->
            val passFilter = when (filter) {
                TimelineFilter.ALL -> true
                TimelineFilter.LOVED -> m.key in favourites
                TimelineFilter.VIDEOS -> m.isVideo
                TimelineFilter.NOTED -> m.key in notes
            }
            val passMood = selectedMood == null || hues[m.key]?.let(ColorMood::classify) == selectedMood
            passFilter && passMood
        }
    }
    val months = remember(filtered) { filtered.groupBy { YearMonth.from(it.date()) } }
    val dye = LocalDye.current

    LazyVerticalGrid(
        GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), state, contentPadding = insets,
        verticalArrangement = Arrangement.spacedBy(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (showControls) {
            item("controls", { GridItemSpan(maxLineSpan) }, "controls") {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Filter chips + Our Story Stats & Time Machine shortcuts.
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TimelineFilter.entries.forEach { f ->
                            val on = filter == f
                            Text(
                                f.label,
                                Modifier.clip(CircleShape)
                                    .background(if (on) dye.accent else dye.raised)
                                    .clickable { filter = f }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                color = if (on) dye.ground else dye.ink,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Row(
                            Modifier.clip(CircleShape).background(dye.raised).clickable { statsOpen = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_stats), "Our story stats", Modifier.size(16.dp), tint = dye.accent)
                            Text("Our story", style = MaterialTheme.typography.labelLarge)
                        }
                        if (onRandomDay != null) {
                            Row(
                                Modifier.clip(CircleShape).background(dye.raised).clickable(onClick = onRandomDay)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_dice), "Jump to a random day", Modifier.size(16.dp), tint = dye.accent)
                                Text("Random day", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    // Color mood dot filter ribbon (once HueIndexer has populated moods).
                    if (availableMoods.size >= 2) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Mood", color = dye.ink.copy(alpha = 0.65f), style = MaterialTheme.typography.labelMedium)
                            ColorMood.entries.filter { it in availableMoods }.forEach { mood ->
                                val on = selectedMood == mood
                                Row(
                                    Modifier.clip(CircleShape)
                                        .background(if (on) dye.accent.copy(alpha = 0.25f) else dye.raised.copy(alpha = 0.55f))
                                        .then(if (on) Modifier.border(1.5.dp, dye.accent, CircleShape) else Modifier)
                                        .clickable { selectedMood = if (on) null else mood }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(mood.swatchHex)))
                                    if (on) Text(mood.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item("empty", { GridItemSpan(maxLineSpan) }, "empty") {
                Text(
                    "No memories match that filter yet.",
                    Modifier.padding(24.dp),
                    color = dye.ink.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            months.forEach { (month, items) ->
                item(month.toString(), { GridItemSpan(maxLineSpan) }, "month") {
                    Text(
                        Dates.month(month.atDay(1)), Modifier.padding(start = 20.dp, top = 24.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                items(items, { it.key }, contentType = { "media" }) { m ->
                    Thumb(m, m.key in favourites, m.key in notes) { onOpen(filtered, m) }
                }
            }
        }
    }

    if (statsOpen) {
        StoryStatsSheet(
            media = media,
            favourites = favourites,
            notes = notes,
            hues = hues,
            together = together,
            onDismiss = { statsOpen = false },
        )
    }
}

@Composable
private fun Thumb(m: Media, loved: Boolean, noted: Boolean, onClick: () -> Unit) =
    Box(Modifier.aspectRatio(1f).clickable(onClick = onClick)) {
        Photo(m, Modifier.fillMaxSize())
        if (m.isVideo) PlayMark(Modifier.align(Alignment.TopEnd).padding(6.dp), 24.dp)
        if (loved) Icon(painterResource(R.drawable.ic_heart), "Favourite", Modifier.align(Alignment.BottomStart).padding(6.dp).size(16.dp), Color.White)
        if (noted) Box(
            Modifier.align(Alignment.BottomEnd).padding(7.dp).size(8.dp)
                .clip(CircleShape).background(LocalDye.current.accent),
        )
    }

@Composable
private fun StoryStatsSheet(
    media: List<Media>,
    favourites: Set<String>,
    notes: Map<String, String>,
    hues: Map<String, HueInfo>,
    together: LocalDate?,
    onDismiss: () -> Unit,
) {
    val dye = LocalDye.current
    val photos = media.count { !it.isVideo }
    val videos = media.size - photos
    val oldest = media.minByOrNull { it.takenAt }?.date()
    val newest = media.maxByOrNull { it.takenAt }?.date()
    val span = if (oldest != null && newest != null) Dates.span(oldest, newest) else "—"
    val busiest = remember(media) {
        media.groupBy { YearMonth.from(it.date()) }.maxByOrNull { it.value.size }
    }
    val moodCounts = remember(media, hues) {
        val counts = media.mapNotNull { m -> hues[m.key]?.let(ColorMood::classify) }.groupingBy { it }.eachCount()
        ColorMood.entries.mapNotNull { mood -> counts[mood]?.let { mood to it } }.sortedByDescending { it.second }
    }
    val totalMoods = moodCounts.sumOf { it.second }.coerceAtLeast(1)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = dye.ground, contentColor = dye.ink) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Our story in numbers", style = MaterialTheme.typography.headlineSmall)

            if (together != null) {
                val days = Dates.daysTogether(together, LocalDate.now())
                if (days > 0) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(dye.accent.copy(alpha = 0.2f))
                            .border(1.dp, dye.accent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                    ) {
                        Column {
                            Text("Day %,d together".format(java.util.Locale.ENGLISH, days), color = dye.accent, style = MaterialTheme.typography.headlineSmall)
                            Text("Since ${Dates.long(together)}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Memories", media.size.toString(), "$photos photos · $videos clips", Modifier.weight(1f))
                StatCard("Span", span, oldest?.let { "From ${Dates.shortDate(it)}" } ?: "", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Loved", favourites.size.toString(), "Marked with a heart", Modifier.weight(1f))
                StatCard("Notes", notes.size.toString(), "Handwritten whispers", Modifier.weight(1f))
            }

            if (busiest != null) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(dye.raised).padding(14.dp)) {
                    Column {
                        Text("Busiest month", color = dye.ink.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                        Text("${Dates.month(busiest.key.atDay(1))} · ${Dates.count(busiest.value.size, "memory")}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            if (moodCounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your colour DNA", style = MaterialTheme.typography.titleMedium)
                    Row(
                        Modifier.fillMaxWidth().height(16.dp).clip(CircleShape),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        moodCounts.forEach { (mood, count) ->
                            Box(
                                Modifier.weight(count.toFloat() / totalMoods).fillMaxHeight()
                                    .background(Color(mood.swatchHex)),
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        moodCounts.take(4).forEach { (mood, count) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(mood.swatchHex)))
                                Text("${mood.label} ${(count * 100 / totalMoods)}%", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    val dye = LocalDye.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(dye.raised).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = dye.ink.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
        Text(value, color = dye.accent, style = MaterialTheme.typography.headlineSmall)
        if (detail.isNotEmpty()) Text(detail, color = dye.ink.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun HiddenScreen(media: List<Media>, onOpen: (Media) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopRow("Hidden", onBack)
        if (media.isEmpty()) Text("Nothing is hidden.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge)
        else Timeline(media, rememberLazyGridState(), PaddingValues(0.dp), emptySet(), showControls = false) { _, clicked -> onOpen(clicked) }
    }
}

@Composable
fun TopRow(title: String, onBack: (() -> Unit)?) = Row(Modifier.padding(4.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (onBack != null) RoundButton(R.drawable.ic_back, "Back", onClick = onBack)
    Text(title, Modifier.padding(start = if (onBack == null) 16.dp else 4.dp), style = MaterialTheme.typography.headlineSmall)
}
