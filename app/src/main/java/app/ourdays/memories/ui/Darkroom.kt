package app.ourdays.memories.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.hypot

@Composable
fun DarkroomEdition(
    issue: Issue,
    motionEnabled: Boolean,
    onOpen: (Media) -> Unit,
) {
    var at by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    val m = issue.items[at.coerceIn(issue.items.indices)]
    var rawProgress by rememberSaveable(issue.id, at) { mutableFloatStateOf(0.06f) }
    var milestone by remember(issue.id, at) { mutableIntStateOf(0) }
    val wobble = remember(issue.id, at) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val dye = LocalDye.current

    val progress by animateFloatAsState(rawProgress.coerceIn(0f, 1f), tween(260), label = "develop")
    val developed = rawProgress >= 0.99f

    fun pump(amount: Float) {
        if (rawProgress >= 1f) return
        val next = (rawProgress + amount).coerceAtMost(1f)
        rawProgress = next
        val nextStep = (next * 4f).toInt()
        if (nextStep > milestone) {
            milestone = nextStep
            haptics.performHapticFeedback(if (next >= 1f) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        }
        scope.launch {
            wobble.snapTo(if (nextStep % 2 == 0) 4.5f else -4.5f)
            wobble.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
        }
    }

    ShakeListener(enabled = motionEnabled && !developed) { impulse ->
        pump(impulse)
    }

    LaunchedEffect(issue.id, at) {
        wobble.snapTo(-6f)
        wobble.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow))
    }

    // Build a live chemical emulsion ColorMatrix: dark amber fog -> silver monochrome -> rich full colour.
    val colorFilter = remember(progress) {
        val sat = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val exposure = (0.14f + progress * 0.86f).coerceIn(0.14f, 1f)
        val warmLift = (1f - progress) * 28f
        val matrix = ColorMatrix().apply { setToSaturation(sat) }
        val arr = matrix.values
        for (i in 0..2) {
            val row = i * 5
            arr[row] *= exposure
            arr[row + 1] *= exposure
            arr[row + 2] *= exposure
        }
        arr[4] += warmLift * 1.1f
        arr[9] += warmLift * 0.55f
        arr[14] += warmLift * 0.12f
        ColorFilter.colorMatrix(matrix)
    }

    Box(Modifier.fillMaxSize()) {
        // Warm safelight glow that fades away as the Polaroid finishes developing.
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    listOf(Color(0xFF9E2B25).copy(alpha = (1f - progress) * 0.32f), Color.Transparent),
                ),
            ),
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .fillMaxWidth(0.88f)
                        .graphicsLayer {
                            rotationZ = wobble.value - 2.2f * (1f - progress)
                            val scale = 0.96f + progress * 0.04f
                            scaleX = scale
                            scaleY = scale
                        }
                        .shadow(14.dp, RoundedCornerShape(8.dp))
                        .background(Paper, RoundedCornerShape(8.dp))
                        .semantics {
                            contentDescription = if (developed) "Developed Polaroid" else "Developing Polaroid"
                            onClick(if (developed) "Open" else "Fan to develop") {
                                if (developed) onOpen(m) else pump(0.24f)
                                true
                            }
                        }
                        .clickable {
                            if (developed) onOpen(m) else pump(0.22f)
                        }
                        .pointerInput(issue.id, at, developed) {
                            if (developed) return@pointerInput
                            detectDragGestures { change, drag ->
                                change.consume()
                                val dist = hypot(drag.x, drag.y)
                                if (dist > 6f) pump((dist / 1400f).coerceAtMost(0.06f))
                            }
                        }
                        .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 14.dp),
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.92f).clip(RoundedCornerShape(3.dp)).background(Color(0xFF140D0E))) {
                        Photo(m, Modifier.fillMaxSize(), colorFilter = colorFilter)
                        // Emulsion dark veil fading out as chemical development completes.
                        Box(Modifier.fillMaxSize().background(Color(0xFF1C1010).copy(alpha = ((1f - progress) * 0.84f).coerceIn(0f, 0.84f))))
                        androidx.compose.animation.AnimatedVisibility(
                            visible = developed,
                            modifier = Modifier.align(Alignment.BottomEnd),
                            enter = fadeIn(tween(600)),
                        ) {
                            DateStamp(m, Modifier.padding(14.dp), 18.dp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().heightIn(min = 38.dp), Alignment.Center) {
                        if (developed) {
                            Text(
                                "${Dates.ago(m.date(), LocalDate.now())} · ${Dates.shortDate(m.date())}",
                                color = Pencil,
                                fontFamily = Hand,
                                fontSize = 26.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                "Shake phone or tap to fan (${(progress * 100).toInt()}%)",
                                color = Pencil.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            if (!developed) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(0.75f).height(6.dp).clip(CircleShape),
                    color = dye.accent,
                    trackColor = dye.raised,
                )
            }

            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (developed) "Developed · tap print to zoom" else "Print ${at + 1} of ${issue.items.size}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!developed) {
                    TextButton({ pump(1f) }) { Text("Reveal", style = MaterialTheme.typography.titleMedium) }
                } else if (at < issue.items.lastIndex) {
                    TextButton({ at++ }) { Text("Next print", style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}
