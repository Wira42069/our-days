package app.ourdays.memories.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.ColorMood
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.HueInfo
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media

@Composable
fun ColorMatchEdition(
    issue: Issue,
    pool: List<Media>,
    hues: Map<String, HueInfo>,
    onMoodDye: (Dye) -> Unit,
    onOpen: (List<Media>, Media) -> Unit,
) {
    val grouped = remember(pool, hues) {
        pool.filter { !it.isVideo }
            .mapNotNull { m -> hues[m.key]?.let { ColorMood.classify(it) to m } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size >= 2 }
    }
    val initialMood = remember(issue.id, grouped) {
        ColorMood.entries.find { it.label == issue.headline } ?: grouped.keys.firstOrNull() ?: ColorMood.ROSE
    }
    var selected by remember(issue.id) { mutableStateOf(initialMood) }

    LaunchedEffect(selected) {
        onMoodDye(dye(selected.dyeHue, selected.dyeSat))
    }

    val shown = remember(selected, grouped, issue) {
        val fromMood = grouped[selected]?.sortedBy { it.takenAt }
        if (!fromMood.isNullOrEmpty()) fromMood else issue.items
    }
    val spanText = remember(shown) {
        if (shown.size >= 2) Dates.span(shown.first().date(), shown.last().date()) else ""
    }
    val dye = LocalDye.current

    Column(Modifier.fillMaxSize()) {
        // Interactive colour mood ribbon.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ColorMood.entries.filter { it in grouped || it == initialMood }.forEach { mood ->
                val on = mood == selected
                Row(
                    Modifier.clip(CircleShape)
                        .background(if (on) dye.accent else dye.raised)
                        .clickable { selected = mood }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.size(12.dp).clip(CircleShape)
                            .background(Color(mood.swatchHex))
                            .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                    )
                    Text(
                        mood.label,
                        color = if (on) dye.ground else dye.ink,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        Crossfade(selected to shown, animationSpec = tween(380), label = "colorMood") { (mood, items) ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp, 8.dp, 14.dp, 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(dye.raised.copy(alpha = 0.7f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(mood.swatchHex)))
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${Dates.count(items.size, "memory")} in ${mood.label}", style = MaterialTheme.typography.titleMedium)
                            if (spanText.isNotEmpty()) {
                                Text("Echoing across $spanText", style = MaterialTheme.typography.bodySmall, color = dye.ink.copy(alpha = 0.75f))
                            }
                        }
                    }
                }
                items(items, key = { it.key }) { m ->
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.84f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpen(items, m) },
                    ) {
                        Photo(m, Modifier.fillMaxSize())
                        DateStamp(m, Modifier.align(Alignment.BottomEnd).padding(12.dp), 15.dp)
                    }
                }
            }
        }
    }
}
