package app.ourdays.memories.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import kotlinx.coroutines.launch

@Composable
fun ThenNowEdition(issue: Issue) {
    var pair by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    val pairs = remember(issue) { issue.items.chunked(2).filter { it.size == 2 } }
    val (then, now) = pairs.getOrNull(pair % pairs.size.coerceAtLeast(1)) ?: return
    val split = remember(issue.id, pair) { Animatable(1f) }
    val scope = rememberCoroutineScope()
    // Opens on the older picture, then slides over to show there is another underneath.
    LaunchedEffect(issue.id, pair) { split.animateTo(0.5f, tween(1100, delayMillis = 500)) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).pointerInput(issue.id, pair) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var x = down.position.x
                    do {
                        val to = (x / size.width).coerceIn(0f, 1f)
                        scope.launch { split.snapTo(to) }
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                        x = event.changes.first().position.x
                    } while (event.changes.any { it.pressed })
                }
            },
        ) {
            Photo(now, Modifier.fillMaxSize())
            Photo(then, Modifier.fillMaxSize().drawWithContent {
                clipRect(right = size.width * split.value) { this@drawWithContent.drawContent() }
            })
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((maxWidth.toPx() * split.value - 22.dp.toPx()).toInt(), 0) }.fillMaxHeight().width(44.dp), Alignment.Center) {
                Box(Modifier.fillMaxHeight().width(3.dp).background(Paper))
                Box(Modifier.size(34.dp).shadow(4.dp, CircleShape).background(Paper, CircleShape))
            }
            DateStamp(then, Modifier.align(Alignment.BottomStart).padding(18.dp))
            DateStamp(now, Modifier.align(Alignment.BottomEnd).padding(18.dp))
        }
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${Dates.span(then.date(), now.date())} apart", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (pairs.size > 1) TextButton({ pair = (pair + 1) % pairs.size }) { Text("Next pair", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
