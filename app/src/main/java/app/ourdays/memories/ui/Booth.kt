package app.ourdays.memories.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourdays.memories.daily.KeepsakeArt
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun BoothEdition(
    issue: Issue,
    motionEnabled: Boolean,
    onReshuffle: () -> Unit,
    onOpen: (Media) -> Unit,
) {
    val frames = remember(issue.id) { issue.items.take(4) }
    val sensorTilt by rememberTiltState(motionEnabled)
    var dragTilt by remember(issue.id) { mutableStateOf(Offset.Zero) }
    val smoothDrag by animateOffsetAsState(
        dragTilt,
        spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "boothDrag",
    )
    val tilt = Offset(
        (sensorTilt.x + smoothDrag.x).coerceIn(-1f, 1f),
        (sensorTilt.y + smoothDrag.y).coerceIn(-1f, 1f),
    )
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .pointerInput(issue.id) {
                    detectDragGestures(
                        onDragEnd = { dragTilt = Offset.Zero },
                        onDragCancel = { dragTilt = Offset.Zero },
                    ) { change, amount ->
                        change.consume()
                        dragTilt = Offset(
                            (dragTilt.x + amount.x / 220f).coerceIn(-1f, 1f),
                            (dragTilt.y + amount.y / 220f).coerceIn(-1f, 1f),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxHeight(0.95f)
                    .widthIn(max = 264.dp)
                    .fillMaxWidth(0.72f)
                    .graphicsLayer {
                        rotationY = tilt.x * 13f
                        rotationX = -tilt.y * 10f
                        cameraDistance = 14f * density
                    }
                    .shadow(16.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(Paper),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    frames.forEach { m ->
                        Box(
                            Modifier.weight(1f).fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpen(m) },
                        ) {
                            Photo(m, Modifier.fillMaxSize())
                            DateStamp(m, Modifier.align(Alignment.BottomEnd).padding(8.dp), 12.dp)
                        }
                    }
                    Text(
                        "Our Days · ${Dates.shortDate(LocalDate.now())}",
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        color = Pencil,
                        fontFamily = Hand,
                        fontSize = 23.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }

                // Live holographic iridescent light sheen gliding across the strip with tilt.
                Canvas(Modifier.fillMaxSize()) {
                    val shift = (tilt.x * 0.65f + tilt.y * 0.45f)
                    val startX = size.width * (shift - 0.35f)
                    val startY = size.height * (shift * 0.7f - 0.25f)
                    val sheen = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x38FF9AD5),
                            Color(0x52FFFFFF),
                            Color(0x368AE8FF),
                            Color.Transparent,
                        ),
                        start = Offset(startX, startY),
                        end = Offset(startX + size.width * 1.15f, startY + size.height * 0.7f),
                    )
                    drawRect(sheen, blendMode = BlendMode.Screen)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onReshuffle) { Text("New strip", style = MaterialTheme.typography.titleMedium) }
            MainButton(if (sharing) "Saving..." else "Share strip", enabled = !sharing) {
                sharing = true
                scope.launch {
                    KeepsakeArt(context).shareStrip(frames)
                    sharing = false
                }
            }
        }
    }
}
