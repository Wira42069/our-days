package app.ourdays.memories.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private data class StarPoint(val nx: Float, val ny: Float, val depth: Float, val phase: Float)

@Composable
fun ConstellationEdition(
    issue: Issue,
    motionEnabled: Boolean,
    onOpen: (Media) -> Unit,
) {
    val stars = remember(issue.id) { issue.items.sortedBy { it.takenAt } }
    val dye = LocalDye.current
    val tilt by rememberTiltState(motionEnabled)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val points = remember(issue.id, stars.size) {
        val rng = Random(issue.id.hashCode())
        // Lay memory stars along a poetic winding arc from bottom-left to top-right with subtle variation.
        stars.indices.map { i ->
            val t = if (stars.size <= 1) 0.5f else i.toFloat() / (stars.size - 1)
            val baseX = 0.16f + 0.68f * (0.5f + 0.44f * sin(t * PI * 2.1 + 0.4).toFloat())
            val baseY = 0.84f - 0.68f * t
            StarPoint(
                nx = (baseX + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.11f, 0.89f),
                ny = (baseY + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(0.12f, 0.88f),
                depth = 0.6f + rng.nextFloat() * 0.8f,
                phase = rng.nextFloat() * 6.28f,
            )
        }
    }
    val dust = remember(issue.id) {
        val rng = Random(issue.id.hashCode() xor 0x5A5A)
        List(55) {
            StarPoint(rng.nextFloat(), rng.nextFloat(), 0.25f + rng.nextFloat() * 0.45f, rng.nextFloat() * 6.28f)
        }
    }

    var selected by remember(issue.id) { mutableIntStateOf(0) }
    var tracing by remember(issue.id) { mutableStateOf(false) }
    val comet = remember(issue.id) { Animatable(0f) }

    val twinkleTransition = rememberInfiniteTransition(label = "twinkle")
    val twinkle by twinkleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "twinklePhase",
    )

    fun startTrace() {
        if (stars.size < 2) return
        scope.launch {
            tracing = true
            comet.snapTo(0f)
            comet.animateTo((stars.size - 1).toFloat(), tween(stars.size * 700, easing = LinearEasing))
            tracing = false
        }
    }

    LaunchedEffect(comet.value, tracing) {
        if (tracing) {
            val nearest = comet.value.toInt().coerceIn(stars.indices)
            if (nearest != selected) selected = nearest
        }
    }

    val chosen = stars.getOrNull(selected.coerceIn(stars.indices))

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0A0918), dye.ground.copy(alpha = 0.92f), Color(0xFF100C1E)),
                    ),
                )
                .pointerInput(points) {
                    detectTapGestures { tap ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val best = points.indices.minByOrNull { i ->
                            val p = points[i]
                            val sx = p.nx * w + tilt.x * 26f * p.depth
                            val sy = p.ny * h + tilt.y * 26f * p.depth
                            hypot(tap.x - sx, tap.y - sy)
                        }
                        if (best != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tracing = false
                            selected = best
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                // Twinkling deep-sky dust stars with subtle 3D tilt parallax.
                dust.forEach { d ->
                    val alpha = 0.22f + 0.55f * (0.5f + 0.5f * sin(twinkle + d.phase))
                    val x = (d.nx * w + tilt.x * 16f * d.depth).coerceIn(0f, w)
                    val y = (d.ny * h + tilt.y * 16f * d.depth).coerceIn(0f, h)
                    drawCircle(Color.White.copy(alpha = alpha), radius = 1.4.dp.toPx() * d.depth, center = Offset(x, y))
                }

                val coords = points.map { p ->
                    Offset(p.nx * w + tilt.x * 26f * p.depth, p.ny * h + tilt.y * 26f * p.depth)
                }

                // Glowing constellation lines linking chronological memories.
                for (i in 0 until coords.lastIndex) {
                    val lit = i < selected || (tracing && i <= comet.value.toInt())
                    drawLine(
                        color = if (lit) dye.accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.22f),
                        start = coords[i],
                        end = coords[i + 1],
                        strokeWidth = (if (lit) 2.2f else 1.2f).dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Memory stars.
                coords.forEachIndexed { i, pos ->
                    val active = i == selected
                    val pulse = 0.85f + 0.25f * sin(twinkle * 1.4f + points[i].phase)
                    val glowR = (if (active) 24f else 11f).dp.toPx() * pulse
                    drawCircle(
                        Brush.radialGradient(
                            listOf((if (active) dye.accent else Color.White).copy(alpha = if (active) 0.55f else 0.28f), Color.Transparent),
                            center = pos,
                            radius = glowR,
                        ),
                        radius = glowR,
                        center = pos,
                    )
                    drawCircle(
                        color = if (active) dye.accent else Color.White,
                        radius = (if (active) 6.5f else 3.6f).dp.toPx(),
                        center = pos,
                    )
                }

                // Animated shooting-star comet travelling along the constellation path.
                if (tracing && coords.size >= 2) {
                    val seg = comet.value.toInt().coerceIn(0, coords.lastIndex - 1)
                    val frac = (comet.value - seg).coerceIn(0f, 1f)
                    val a = coords[seg]
                    val b = coords[seg + 1]
                    val head = Offset(a.x + (b.x - a.x) * frac, a.y + (b.y - a.y) * frac)
                    val tailFrac = (frac - 0.35f).coerceAtLeast(0f)
                    val tail = Offset(a.x + (b.x - a.x) * tailFrac, a.y + (b.y - a.y) * tailFrac)
                    drawLine(
                        Brush.linearGradient(listOf(Color.Transparent, Color(0xFFFFE7A8), Color.White), tail, head),
                        start = tail,
                        end = head,
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(Color.White, 5.dp.toPx(), head)
                }
            }

            // Blooming floating memory halo card for the selected star.
            androidx.compose.animation.AnimatedVisibility(
                visible = chosen != null,
                modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp),
                enter = fadeIn(tween(240)) + scaleIn(tween(260), 0.92f),
                exit = fadeOut(tween(160)),
            ) {
                if (chosen != null) {
                    Row(
                        Modifier.fillMaxWidth()
                            .shadow(12.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(dye.raised.copy(alpha = 0.94f))
                            .border(1.dp, dye.accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                            .clickable { onOpen(chosen) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Photo(chosen, Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Star ${selected + 1} of ${stars.size}", color = dye.accent, style = MaterialTheme.typography.labelMedium)
                            Text(Dates.ago(chosen.date(), LocalDate.now()), style = MaterialTheme.typography.titleMedium)
                            Text(Dates.long(chosen.date()), color = dye.ink.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
                        }
                        Box(
                            Modifier.clip(CircleShape).background(dye.accent).padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("Open", color = dye.ground, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (tracing) "Tracing your story..." else "${stars.size} stars across your days",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = { startTrace() }, enabled = !tracing && stars.size >= 2) {
                Text("Trace story", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
