package app.ourdays.memories.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import java.time.LocalDate

private const val COLUMNS = 12
private const val ROWS = 16

@Composable
fun ScratchEdition(issue: Issue) {
    var at by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    val m = issue.items[at.coerceIn(issue.items.indices)]
    var open by rememberSaveable(issue.id, at) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
            Photo(m, Modifier.fillMaxSize())
            DateStamp(m, Modifier.align(Alignment.BottomEnd).padding(20.dp), 22.dp)
            Foil(issue.id to at, open) { open = true }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (open) Dates.ago(m.date(), LocalDate.now()) else "Card ${at + 1} of ${issue.items.size}",
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            )
            if (open && at < issue.items.lastIndex) TextButton({ at++ }) { Text("Next card", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun Foil(card: Any, open: Boolean, onOpen: () -> Unit) {
    val dye = LocalDye.current
    val haptics = LocalHapticFeedback.current
    val alpha by animateFloatAsState(if (open) 0f else 1f, tween(600), label = "foil")
    val rubbed = remember(card) { Path() }
    val cells = remember(card) { mutableSetOf<Int>() }
    var version by remember(card) { mutableIntStateOf(0) }
    if (alpha == 0f) return
    Canvas(
        Modifier.fillMaxSize()
            .graphicsLayer { this.alpha = alpha; compositingStrategy = CompositingStrategy.Offscreen }
            .semantics { contentDescription = "Foil over a photo"; onClick("Reveal") { onOpen(); true } }
            .pointerInput(card, open) {
                if (open) return@pointerInput
                fun mark(p: Offset) {
                    val cx = (p.x / size.width * COLUMNS).toInt()
                    val cy = (p.y / size.height * ROWS).toInt()
                    for (x in cx - 1..cx + 1) for (y in cy - 1..cy + 1) {
                        if (x in 0 until COLUMNS && y in 0 until ROWS) cells += y * COLUMNS + x
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    rubbed.moveTo(down.position.x, down.position.y)
                    rubbed.lineTo(down.position.x + 0.1f, down.position.y)
                    mark(down.position)
                    version++
                    while (true) {
                        val change = awaitPointerEvent().changes.first()
                        if (!change.pressed) break
                        change.historical.forEach { rubbed.lineTo(it.position.x, it.position.y) }
                        rubbed.lineTo(change.position.x, change.position.y)
                        mark(change.position)
                        change.consume()
                        version++
                    }
                    if (cells.size > COLUMNS * ROWS * 0.5f) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpen()
                    }
                }
            },
    ) {
        version // Redraw after each rub.
        val light = lerp(dye.accent, Color.White, 0.35f)
        drawRect(Brush.linearGradient(listOf(dye.accent, light, dye.accent, lerp(dye.accent, dye.ground, 0.25f))))
        // Hearts in rows, turned a little, like the print on a real card.
        val step = size.width / 6
        rotate(-14f) {
            var row = 0
            var y = -size.height * 0.2f
            while (y < size.height * 1.2f) {
                var x = -size.width * 0.3f + if (row % 2 == 0) 0f else step / 2
                while (x < size.width * 1.3f) {
                    drawPath(heart(x, y, step * 0.3f), dye.ground.copy(alpha = 0.22f))
                    x += step
                }
                y += step * 0.8f
                row++
            }
        }
        drawPath(
            rubbed, Color.Black,
            style = Stroke(size.width * 0.15f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = BlendMode.Clear,
        )
    }
}

private fun heart(x: Float, y: Float, s: Float) = Path().apply {
    moveTo(x, y + s * 0.9f)
    cubicTo(x - s * 1.3f, y - s * 0.1f, x - s * 0.6f, y - s, x, y - s * 0.3f)
    cubicTo(x + s * 0.6f, y - s, x + s * 1.3f, y - s * 0.1f, x, y + s * 0.9f)
    close()
}
