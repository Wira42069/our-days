package app.ourdays.memories.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ourdays.memories.R
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import java.time.LocalDate

@Composable
fun PostcardEdition(
    issue: Issue,
    favourites: Set<String>,
    notes: Map<String, String>,
    onFavourite: (Media) -> Unit,
    onSaveNote: (Media, String) -> Unit,
    onOpen: (Media) -> Unit,
) {
    var at by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    val m = issue.items[at.coerceIn(issue.items.indices)]
    var flipped by rememberSaveable(issue.id, at) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val note = notes[m.key].orEmpty()

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "postcardFlip",
    )

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.76f)
                    .graphicsLayer {
                        rotationY = rotation
                        cameraDistance = 14f * density
                    }
                    .shadow(14.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Paper)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        flipped = !flipped
                    },
            ) {
                if (rotation <= 90f) {
                    PostcardFront(m, m.key in favourites, note.isNotEmpty(), onFavourite = { onFavourite(m) }, onOpen = { onOpen(m) })
                } else {
                    Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) {
                        PostcardBack(m, note) { editing = true }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Card ${at + 1} of ${issue.items.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            RoundButton(R.drawable.ic_flip, "Flip postcard") { flipped = !flipped }
            RoundButton(R.drawable.ic_share, "Share postcard") { sharing = true }
            if (issue.items.size > 1) {
                TextButton({ at = (at + 1) % issue.items.size }) {
                    Text("Next", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    if (editing) {
        NoteEditorSheet(m, note, onSave = { onSaveNote(m, it) }, onDismiss = { editing = false })
    }
    if (sharing) {
        ShareCardSheet(m, note.ifBlank { null }, onDismiss = { sharing = false })
    }
}

@Composable
private fun PostcardFront(
    m: Media,
    loved: Boolean,
    hasNote: Boolean,
    onFavourite: () -> Unit,
    onOpen: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
            Photo(m, Modifier.fillMaxSize())
            DateStamp(m, Modifier.align(Alignment.BottomEnd).padding(14.dp), 20.dp)
            HeartButton(loved, Modifier.align(Alignment.TopEnd).padding(6.dp), onFavourite)
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(if (hasNote) "Note on back · Tap to flip" else "Tap to flip", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Dates.ago(m.date(), LocalDate.now()), Modifier.weight(1f), color = Pencil, fontFamily = Hand, fontSize = 27.sp)
            Text(
                "Zoom",
                Modifier.clip(CircleShape).background(Pencil.copy(alpha = 0.08f))
                    .clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 5.dp),
                color = Pencil,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PostcardBack(m: Media, note: String, onEdit: () -> Unit) {
    val dye = LocalDye.current
    Column(Modifier.fillMaxSize().background(Color(0xFFF7F2EC)).padding(20.dp)) {
        // Top postcard header: POST CARD + decorative dye postage stamp & circular postmark.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("POST CARD", color = Pencil.copy(alpha = 0.55f), style = MaterialTheme.typography.labelLarge, letterSpacing = 3.sp)
                Spacer(Modifier.height(4.dp))
                Text(Dates.long(m.date()), color = Pencil, style = MaterialTheme.typography.titleMedium)
                Text(Dates.weekday(m.date()), color = Pencil.copy(alpha = 0.65f), style = MaterialTheme.typography.bodyMedium)
            }
            // Decorative postage stamp tinted with the photo's Dye accent.
            Box(
                Modifier.size(64.dp, 74.dp)
                    .background(dye.accent.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                    .border(2.dp, dye.accent, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.ic_heart), null, Modifier.size(22.dp), tint = dye.ground)
                    Text("OUR DAYS", color = dye.ground, fontSize = 8.sp, letterSpacing = 1.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // Ruled correspondence area with handwritten note.
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onEdit)
                .padding(vertical = 8.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val lineGap = 38.dp.toPx()
                var y = lineGap
                while (y < size.height) {
                    drawLine(Pencil.copy(alpha = 0.14f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    y += lineGap
                }
            }
            if (note.isBlank()) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Tap here to leave a handwritten note...",
                        color = Pencil.copy(alpha = 0.5f),
                        fontFamily = Hand,
                        fontSize = 30.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("It will resurface on future postcards & in your Feed.", color = Pencil.copy(alpha = 0.45f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            } else {
                Text(
                    note,
                    Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    color = Pencil,
                    fontFamily = Hand,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                )
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Dates.ago(m.date(), LocalDate.now()),
                Modifier.weight(1f),
                color = Pencil.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Box(
                Modifier.clip(CircleShape).background(dye.ground).clickable(onClick = onEdit).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(if (note.isBlank()) "Write note" else "Edit note", color = dye.ink, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
