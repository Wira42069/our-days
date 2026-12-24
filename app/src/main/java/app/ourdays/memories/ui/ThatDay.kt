package app.ourdays.memories.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import java.time.LocalTime
import java.util.Locale

private class Strip(val items: List<Media>, val time: String?)

/** Wide pictures get a row each, upright ones pair up, and the clock shows when the day moves on. */
private fun strips(items: List<Media>): List<Strip> {
    val out = mutableListOf<Strip>()
    var i = 0
    var lastTime = 0L
    while (i < items.size) {
        val m = items[i]
        // Exactly noon means only the date was known, as with WhatsApp pictures.
        val time = m.dateTime().takeIf { it.toLocalTime() != LocalTime.NOON && m.takenAt - lastTime > 45 * 60_000L }
            ?.let { String.format(Locale.ROOT, "%d:%02d", it.hour, it.minute) }
        lastTime = m.takenAt
        val next = items.getOrNull(i + 1)
        val pair = m.aspect < 1f && next != null && next.aspect < 1f && next.takenAt - m.takenAt < 45 * 60_000L
        out += Strip(if (pair) listOf(m, next) else listOf(m), time)
        i += if (pair) 2 else 1
    }
    return out
}

@Composable
fun ThatDayEdition(issue: Issue, onOpen: (Media) -> Unit) {
    val rows = remember(issue) { strips(issue.items) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(rows, key = { it.items.first().key }) { strip ->
            if (strip.time != null) FilmStamp(strip.time, strip.time, Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp), 22.dp)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                strip.items.forEach { m ->
                    val shape = if (strip.items.size == 2) 0.75f else m.aspect.coerceIn(0.8f, 1.9f)
                    Box(Modifier.weight(1f).aspectRatio(shape).clickable { onOpen(m) }) {
                        Photo(m, Modifier.fillMaxSize())
                        if (m.isVideo) PlayMark(Modifier.align(Alignment.Center), 48.dp)
                    }
                }
            }
        }
    }
}
