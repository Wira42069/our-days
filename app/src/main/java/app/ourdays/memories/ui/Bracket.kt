package app.ourdays.memories.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourdays.memories.R
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import kotlin.random.Random

@Composable
fun BracketEdition(
    issue: Issue,
    favourites: Set<String>,
    notes: Map<String, String>,
    onFavourite: (Media) -> Unit,
    onSaveNote: (Media, String) -> Unit,
    onOpen: (Media) -> Unit,
) {
    val entrants = remember(issue.id) {
        if (issue.items.size >= 8) issue.items.take(8) else issue.items.take(4)
    }
    var roundPool by remember(issue.id) { mutableStateOf(entrants) }
    val winners = remember(issue.id) { mutableStateListOf<Media>() }
    var matchIndex by remember(issue.id) { mutableIntStateOf(0) }
    var editingNote by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val dye = LocalDye.current

    fun reset() {
        roundPool = entrants
        winners.clear()
        matchIndex = 0
    }

    if (roundPool.size <= 1) {
        val champion = roundPool.firstOrNull() ?: return
        val loved = champion.key in favourites
        val confettiProgress = remember(champion.key) { Animatable(0f) }
        LaunchedEffect(champion.key) {
            confettiProgress.snapTo(0f)
            confettiProgress.animateTo(1f, tween(2400, easing = LinearEasing))
        }
        val particles = remember(champion.key) {
            val r = Random(champion.key.hashCode())
            List(38) {
                Triple(
                    Offset(r.nextFloat(), -0.15f - r.nextFloat() * 0.45f),
                    Offset((r.nextFloat() - 0.5f) * 0.25f, 1.15f + r.nextFloat() * 0.55f),
                    r.nextFloat() * 360f,
                )
            }
        }

        Box(Modifier.fillMaxSize()) {
            // Subtle confetti shower tinted to the app's Dye palette.
            if (confettiProgress.value < 1f) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = confettiProgress.value
                    val colors = listOf(dye.accent, Paper, Color(0xFFFF7FA8), Color(0xFFFFC978))
                    particles.forEachIndexed { i, (start, vel, spin) ->
                        val cx = (start.x + vel.x * t) * size.width
                        val cy = (start.y + vel.y * t) * size.height
                        val alpha = (1f - (t - 0.65f).coerceAtLeast(0f) / 0.35f).coerceIn(0f, 1f)
                        rotate(spin + t * 420f, Offset(cx, cy)) {
                            drawRect(colors[i % colors.size].copy(alpha = alpha), Offset(cx, cy), Size(10.dp.toPx(), 6.dp.toPx()))
                        }
                    }
                }
            }

            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("TODAY'S CHAMPION", color = dye.accent, style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp)
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth(0.86f).rotate(-1.6f).shadow(14.dp, RoundedCornerShape(10.dp))
                        .background(Paper, RoundedCornerShape(10.dp))
                        .clickable { onOpen(champion) }
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.95f).clip(RoundedCornerShape(6.dp))) {
                        Photo(champion, Modifier.fillMaxSize())
                        DateStamp(champion, Modifier.align(Alignment.BottomEnd).padding(12.dp), 18.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        notes[champion.key]?.takeIf { it.isNotBlank() } ?: Dates.long(champion.date()),
                        color = Pencil, fontFamily = Hand, fontSize = 27.sp, textAlign = TextAlign.Center, maxLines = 2,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MainButton(if (loved) "Loved ♥" else "Favourite") { onFavourite(champion) }
                    RoundButton(R.drawable.ic_note, "Write a note") { editingNote = true }
                    RoundButton(R.drawable.ic_share, "Share champion") { sharing = true }
                }
                TextButton(::reset) { Text("Play again") }
            }
        }

        if (editingNote) {
            NoteEditorSheet(champion, notes[champion.key].orEmpty(), onSave = { onSaveNote(champion, it) }, onDismiss = { editingNote = false })
        }
        if (sharing) {
            ShareCardSheet(champion, notes[champion.key], onDismiss = { sharing = false })
        }
        return
    }

    val totalMatches = roundPool.size / 2
    val pairStart = (matchIndex * 2).coerceAtMost(roundPool.size - 2)
    val left = roundPool[pairStart]
    val right = roundPool[pairStart + 1]
    val stageName = when (roundPool.size) {
        8 -> "Quarterfinal · ${matchIndex + 1} of $totalMatches"
        4 -> "Semifinal · ${matchIndex + 1} of $totalMatches"
        else -> "Final round"
    }

    fun pick(winner: Media) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        winners += winner
        if (matchIndex + 1 < totalMatches) {
            matchIndex++
        } else {
            roundPool = winners.toList()
            winners.clear()
            matchIndex = 0
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stageName, Modifier.weight(1f), color = dye.accent, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(totalMatches) { i ->
                    Box(
                        Modifier.size(if (i == matchIndex) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (i <= matchIndex) dye.accent else dye.raised),
                    )
                }
            }
        }

        AnimatedContent(
            targetState = left to right,
            contentKey = { (a, b) -> "${a.key}-${b.key}" },
            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
            transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(300), 0.95f)) togetherWith fadeOut(tween(180)) },
            label = "bracketMatch",
        ) { (top, bottom) ->
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(top, bottom).forEach { candidate ->
                        Box(
                            Modifier.weight(1f).fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { pick(candidate) },
                        ) {
                            Photo(candidate, Modifier.fillMaxSize())
                            DateStamp(candidate, Modifier.align(Alignment.BottomEnd).padding(14.dp), 17.dp)
                        }
                    }
                }
                Box(
                    Modifier.align(Alignment.Center).size(48.dp)
                        .shadow(8.dp, CircleShape)
                        .background(dye.accent, CircleShape),
                    Alignment.Center,
                ) {
                    Text("VS", color = dye.ground, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
