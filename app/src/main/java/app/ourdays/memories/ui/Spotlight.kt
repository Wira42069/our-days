package app.ourdays.memories.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun SpotlightEdition(
    issue: Issue,
    motionEnabled: Boolean,
    onOpen: (Media) -> Unit,
) {
    var at by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    val m = issue.items[at.coerceIn(issue.items.indices)]
    val litSparks = remember(issue.id, at) { mutableStateSetOf<Int>() }
    var unlocked by rememberSaveable(issue.id, at) { mutableStateOf(false) }
    var lantern by remember(issue.id, at) { mutableStateOf(Offset(0.5f, 0.45f)) }
    val tilt by rememberTiltState(motionEnabled && !unlocked)
    val haptics = LocalHapticFeedback.current
    val dye = LocalDye.current

    // 3 hidden spark targets across the memory frame.
    val sparks = remember(issue.id, at) {
        val r = Random((issue.id + at).hashCode())
        listOf(
            Offset(0.22f + r.nextFloat() * 0.18f, 0.22f + r.nextFloat() * 0.16f),
            Offset(0.60f + r.nextFloat() * 0.20f, 0.42f + r.nextFloat() * 0.16f),
            Offset(0.26f + r.nextFloat() * 0.44f, 0.68f + r.nextFloat() * 0.14f),
        )
    }

    val fireflies = remember(issue.id, at) {
        val r = Random((issue.id + at).hashCode() xor 0x33FF)
        List(24) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat() * 6.28f) }
    }

    val driftTransition = rememberInfiniteTransition(label = "fireflies")
    val driftPhase by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "driftPhase",
    )

    val beam = Offset(
        (lantern.x + tilt.x * 0.22f).coerceIn(0.05f, 0.95f),
        (lantern.y + tilt.y * 0.22f).coerceIn(0.05f, 0.95f),
    )

    LaunchedEffect(beam, unlocked) {
        if (unlocked) return@LaunchedEffect
        sparks.forEachIndexed { idx, s ->
            if (idx !in litSparks && hypot(beam.x - s.x, beam.y - s.y) < 0.14f) {
                litSparks += idx
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (litSparks.size == sparks.size) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    unlocked = true
                }
            }
        }
    }

    val veilAlpha by animateFloatAsState(if (unlocked) 0f else 0.93f, tween(850), label = "spotlightVeil")

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .then(if (unlocked) Modifier.clickable { onOpen(m) } else Modifier),
        ) {
            Photo(m, Modifier.fillMaxSize())
            androidx.compose.animation.AnimatedVisibility(unlocked, Modifier.align(Alignment.BottomEnd), enter = fadeIn(tween(600))) {
                DateStamp(m, Modifier.padding(20.dp), 22.dp)
            }

            if (veilAlpha > 0.01f) {
                Canvas(
                    Modifier.fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .semantics {
                            contentDescription = "Dark lantern canvas"
                            onClick("Illuminate") { unlocked = true; true }
                        }
                        .pointerInput(issue.id, at, unlocked) {
                            if (unlocked) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                lantern = Offset(
                                    (down.position.x / size.width).coerceIn(0f, 1f),
                                    (down.position.y / size.height).coerceIn(0f, 1f),
                                )
                                while (true) {
                                    val change = awaitPointerEvent().changes.first()
                                    if (!change.pressed) break
                                    lantern = Offset(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f),
                                    )
                                    change.consume()
                                }
                            }
                        },
                ) {
                    val center = Offset(beam.x * size.width, beam.y * size.height)
                    val beamRadius = size.minDimension * 0.34f

                    // Midnight veil over the photo.
                    drawRect(Color(0xFF0A0812).copy(alpha = veilAlpha))

                    // Warm lantern cutout punching cleanly through the darkness.
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.Black,
                            0.62f to Color.Black.copy(alpha = 0.92f),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = beamRadius,
                        ),
                        radius = beamRadius,
                        center = center,
                        blendMode = BlendMode.DstOut,
                    )

                    // Subtle golden warmth halo around the beam rim.
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0x30FFD48A), Color.Transparent),
                            center = center,
                            radius = beamRadius * 1.15f,
                        ),
                        radius = beamRadius * 1.15f,
                        center = center,
                    )

                    // Softly drifting golden fireflies.
                    fireflies.forEach { (fx, fy, ph) ->
                        val x = (fx * size.width + cos(driftPhase + ph) * 18f)
                        val y = (fy * size.height + sin(driftPhase * 0.8f + ph) * 18f)
                        val a = (0.25f + 0.55f * (0.5f + 0.5f * sin(driftPhase * 1.5f + ph))) * veilAlpha
                        drawCircle(Color(0xFFFFE29A).copy(alpha = a), 2.3.dp.toPx(), Offset(x, y))
                    }

                    // The 3 glowing spark orbs waiting to be woken by the beam.
                    sparks.forEachIndexed { idx, s ->
                        val pos = Offset(s.x * size.width, s.y * size.height)
                        val awake = idx in litSparks
                        val pulse = 0.85f + 0.28f * sin(driftPhase * 2f + idx * 1.7f)
                        val r = (if (awake) 18f else 12f).dp.toPx() * pulse
                        drawCircle(
                            Brush.radialGradient(
                                listOf((if (awake) dye.accent else Color(0xFFFFD87A)).copy(alpha = 0.85f * veilAlpha), Color.Transparent),
                                center = pos,
                                radius = r * 2.2f,
                            ),
                            radius = r * 2.2f,
                            center = pos,
                        )
                        drawCircle(
                            color = (if (awake) dye.accent else Color(0xFFFFEEB8)).copy(alpha = veilAlpha),
                            radius = (if (awake) 6.5f else 4.5f).dp.toPx(),
                            center = pos,
                        )
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (unlocked) "${Dates.ago(m.date(), LocalDate.now())} · tap to open"
                else "Sparks lit: ${litSparks.size} of ${sparks.size}  (scene ${at + 1}/${issue.items.size})",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            if (!unlocked) {
                TextButton({ unlocked = true }) { Text("Illuminate", style = MaterialTheme.typography.titleMedium) }
            } else if (at < issue.items.lastIndex) {
                TextButton({ at++ }) { Text("Next scene", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
