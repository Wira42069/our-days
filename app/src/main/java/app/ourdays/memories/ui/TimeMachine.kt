package app.ourdays.memories.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun TimeMachineEdition(
    issue: Issue,
    onOpen: (List<Media>, Media) -> Unit,
) {
    val eras = remember(issue.id) {
        issue.items.groupBy { YearMonth.from(it.date()) }.entries.sortedBy { it.key }
    }
    if (eras.isEmpty()) return

    val dye = LocalDye.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dialPos = remember(issue.id) { Animatable((eras.lastIndex).toFloat()) }
    var lastDetent by remember(issue.id) { mutableIntStateOf(eras.lastIndex) }
    var frontCard by remember(issue.id) { mutableIntStateOf(0) }

    val selectedEraIndex = dialPos.value.roundToInt().coerceIn(eras.indices)
    LaunchedEffect(selectedEraIndex) {
        if (selectedEraIndex != lastDetent) {
            lastDetent = selectedEraIndex
            frontCard = 0
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val (month, eraItems) = eras[selectedEraIndex]

    fun spinRandom() {
        if (eras.size < 2) return
        val candidates = eras.indices.filter { it != selectedEraIndex }
        val target = candidates[Random.nextInt(candidates.size)].toFloat()
        scope.launch {
            dialPos.animateTo(target, tween(950, easing = FastOutSlowInEasing))
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Springing 3D fan of Polaroids for the currently dialled month.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val cards = eraItems.take(3)
            cards.forEachIndexed { idx, m ->
                val isFront = idx == (frontCard % cards.size)
                val slot = when {
                    isFront -> 0
                    idx < (frontCard % cards.size) -> -1
                    else -> 1
                }
                val shiftX by animateFloatAsState(
                    targetValue = slot * 78f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                    label = "fanX",
                )
                val rot by animateFloatAsState(
                    targetValue = slot * 9.5f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                    label = "fanRot",
                )
                val scale by animateFloatAsState(
                    targetValue = if (isFront) 1f else 0.87f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                    label = "fanScale",
                )
                Column(
                    Modifier
                        .zIndex(if (isFront) 3f else 1f)
                        .width(216.dp)
                        .graphicsLayer {
                            translationX = shiftX
                            translationY = if (isFront) 0f else 18f
                            rotationZ = rot
                            scaleX = scale
                            scaleY = scale
                        }
                        .shadow(if (isFront) 14.dp else 6.dp, RoundedCornerShape(8.dp))
                        .background(Paper, RoundedCornerShape(8.dp))
                        .clickable {
                            if (isFront) onOpen(eraItems, m) else frontCard = idx
                        }
                        .padding(10.dp),
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.92f).clip(RoundedCornerShape(4.dp))) {
                        Photo(m, Modifier.fillMaxSize())
                        DateStamp(m, Modifier.align(Alignment.BottomEnd).padding(8.dp), 14.dp)
                    }
                    Text(
                        Dates.shortDate(m.date()),
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        color = Pencil, fontFamily = Hand, fontSize = 23.sp, textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }
        }

        // Current era readout + tactile rotary chronometer dial.
        Text(Dates.month(month.atDay(1)), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            "${Dates.count(eraItems.size, "memory")} · drag dial left or right",
            color = dye.ink.copy(alpha = 0.72f),
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(dye.raised.copy(alpha = 0.65f))
                .pointerInput(eras.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val snapped = dialPos.value.roundToInt().coerceIn(eras.indices).toFloat()
                                dialPos.animateTo(snapped, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            val next = (dialPos.value - dragAmount / 68f).coerceIn(0f, eras.lastIndex.toFloat())
                            dialPos.snapTo(next)
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 1.48f)
                val radius = size.width * 0.64f
                drawCircle(
                    color = dye.ground.copy(alpha = 0.85f),
                    radius = radius,
                    center = center,
                )
                drawCircle(
                    color = dye.accent.copy(alpha = 0.45f),
                    radius = radius,
                    center = center,
                    style = Stroke(2.dp.toPx()),
                )

                // Chronometer ticks around the upper arc shifting with dialPos.
                val degreesPerEra = 14f
                val count = eras.size
                for (i in 0 until count) {
                    val deg = -90f + (i - dialPos.value) * degreesPerEra
                    if (deg !in -155f..-25f) continue
                    val rad = deg * PI.toFloat() / 180f
                    val isSelected = i == selectedEraIndex
                    val outer = radius - 8.dp.toPx()
                    val inner = radius - (if (isSelected) 34.dp else 20.dp).toPx()
                    drawLine(
                        color = if (isSelected) dye.accent else dye.ink.copy(alpha = 0.45f),
                        start = Offset(center.x + cos(rad) * inner, center.y + sin(rad) * inner),
                        end = Offset(center.x + cos(rad) * outer, center.y + sin(rad) * outer),
                        strokeWidth = (if (isSelected) 4.dp else 2.dp).toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Fixed golden pointer triangle/dot at 12 o'clock.
                drawCircle(
                    color = dye.accent,
                    radius = 5.dp.toPx(),
                    center = Offset(center.x, center.y - radius - 8.dp.toPx()),
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    eras.first().key.year.toString(),
                    color = dye.ink.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.labelLarge,
                )
                Box(
                    Modifier.clip(CircleShape).background(dye.accent)
                        .clickable { spinRandom() }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text("Spin", color = dye.ground, style = MaterialTheme.typography.labelLarge)
                }
                Text(
                    eras.last().key.year.toString(),
                    color = dye.ink.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}
