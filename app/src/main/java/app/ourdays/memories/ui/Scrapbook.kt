package app.ourdays.memories.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ScrapbookEdition(issue: Issue, onOpen: (Media) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxWidth
    val height = maxHeight
    val rows = (issue.items.size + 1) / 2
    val print = minOf(width * 0.47f, height / rows * 0.86f)
    val random = remember(issue.id) { Random(issue.id.hashCode()) }
    val scatter = remember(issue.id) {
        issue.items.map { Triple(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() * 20f - 10f) }
    }
    var top by remember(issue.id) { mutableIntStateOf(issue.items.size) }
    issue.items.forEachIndexed { i, m ->
        key(issue.id, m.key) {
            val (jx, jy, angle) = scatter.getOrElse(i) { Triple(0f, 0f, 0f) }
            val x = width * (if (i % 2 == 0) 0.265f else 0.735f) - print / 2 + 18.dp * jx
            val y = height * ((i / 2 + 0.5f) / rows) - print * 0.58f + 26.dp * jy
            LoosePrint(m, i, x, y, print, angle, height, lift = { ++top }, onOpen = { onOpen(m) })
        }
    }
}

@Composable
private fun LoosePrint(m: Media, order: Int, x: Dp, y: Dp, size: Dp, startAngle: Float, drop: Dp, lift: () -> Int, onOpen: () -> Unit) {
    var moved by remember { mutableStateOf(Offset.Zero) }
    var angle by remember { mutableFloatStateOf(startAngle) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var layer by remember { mutableIntStateOf(order) }
    val dealt = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L * order)
        dealt.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow))
    }
    val startX = with(LocalDensity.current) { x.toPx() }
    val startY = with(LocalDensity.current) { y.toPx() }
    val fall = with(LocalDensity.current) { (drop + size).toPx() }
    Column(
        Modifier.zIndex(layer.toFloat())
            .width(size)
            .graphicsLayer {
                translationX = startX + moved.x
                translationY = startY + moved.y - fall * (1f - dealt.value)
                rotationZ = angle + 40f * (1f - dealt.value)
                scaleX = zoom
                scaleY = zoom
            }
            .shadow(6.dp, RectangleShape)
            .background(Paper)
            .semantics { onClick("Open") { onOpen(); true } }
            .pointerInput(Unit) { detectTapGestures(onPress = { layer = lift() }, onTap = { onOpen() }) }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, pinch, turn ->
                    // Movement arrives in the print's own turned frame, so turn it back.
                    val a = angle * PI.toFloat() / 180f
                    moved += Offset(pan.x * cos(a) - pan.y * sin(a), pan.x * sin(a) + pan.y * cos(a)) * zoom
                    angle += turn
                    zoom = (zoom * pinch).coerceIn(0.7f, 2.2f)
                }
            }
            .padding(start = 8.dp, top = 8.dp, end = 8.dp),
    ) {
        Box {
            Photo(m, Modifier.fillMaxWidth().aspectRatio(1f))
            if (m.isVideo) PlayMark(Modifier.align(Alignment.Center))
        }
        Text(
            Dates.month(m.date()),
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            Pencil, fontFamily = Hand, fontSize = 25.sp, lineHeight = 28.sp, textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}
