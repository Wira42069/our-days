package app.ourdays.memories.ui

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.ourdays.memories.R
import app.ourdays.memories.daily.KeepsakeArt
import app.ourdays.memories.daily.Stamp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Media
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import kotlinx.coroutines.launch

/** Cropping favours the upper part of a picture, where faces usually are. */
val UpperCentre = BiasAlignment(0f, -0.35f)

val Paper = Color(0xFFFBF9FA)
val Pencil = Color(0xFF33272E)

fun describe(m: Media) = "${if (m.isVideo) "Video" else "Photo"} from ${Dates.long(m.date())}"

@Composable
fun Photo(
    media: Media,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    alignment: Alignment = UpperCentre,
    detail: Int? = null,
    colorFilter: ColorFilter? = null,
    onReady: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val request = remember(media.uri, detail) { request(context, media, detail) }
    AsyncImage(
        request, describe(media), modifier, contentScale = scale, alignment = alignment,
        colorFilter = colorFilter,
        onSuccess = { onReady?.invoke() }, onError = { onReady?.invoke() },
    )
}

private fun request(context: Context, media: Media, detail: Int?) = ImageRequest.Builder(context).data(media.uri)
    .apply { if (detail != null) size(detail).scale(Scale.FIT) }.build()

/** Longest side, in pixels, of pictures shown across the whole screen. */
const val FULL = 2400

/** Gets the next few pictures into memory so that they appear without a pause. */
@Composable
fun LoadAhead(items: List<Media>, index: Int) {
    val context = LocalContext.current
    LaunchedEffect(items, index) {
        val loader = SingletonImageLoader.get(context)
        for (i in index + 1..index + 2) items.getOrNull(i)?.let { loader.enqueue(request(context, it, FULL)) }
    }
}

@Composable
fun PlayMark(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Box(modifier.size(size).background(Color.Black.copy(alpha = 0.45f), CircleShape), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_play), null, Modifier.size(size * 0.7f), tint = Color.White)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoBox(
    uri: Uri,
    playing: Boolean,
    modifier: Modifier = Modifier,
    sound: Boolean = false,
    controls: Boolean = false,
    crop: Boolean = false,
) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            val audio = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
            setAudioAttributes(audio, sound)
            volume = if (sound) 1f else 0f
            repeatMode = if (controls) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    LaunchedEffect(player, sound) {
        val audio = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        player.setAudioAttributes(audio, sound)
        player.volume = if (sound) 1f else 0f
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleStartEffect(player, playing) {
        player.playWhenReady = playing
        onStopOrDispose { player.playWhenReady = false }
    }
    AndroidView(
        factory = { LayoutInflater.from(it).inflate(R.layout.video, null) as PlayerView },
        modifier = modifier,
        update = {
            it.useController = controls
            it.resizeMode = if (crop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            it.player = player
        },
        onRelease = { it.player = null },
    )
}

@Composable
fun FilmStamp(text: String, description: String, modifier: Modifier = Modifier, height: Dp = 18.dp) {
    val density = LocalDensity.current
    val h = with(density) { height.toPx() }
    val w = with(density) { Stamp.width(text, h).toDp() }
    Canvas(modifier.size(w, height).semantics { contentDescription = description }) {
        drawIntoCanvas { Stamp.draw(it.nativeCanvas, text, 0f, 0f, h) }
    }
}

@Composable
fun DateStamp(media: Media, modifier: Modifier = Modifier, height: Dp = 18.dp) =
    FilmStamp(Dates.stamp(media.date()), Dates.long(media.date()), modifier, height)

@Composable
fun RoundButton(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, tint: Color = LocalDye.current.ink, onClick: () -> Unit) {
    IconButton(onClick, modifier.size(48.dp)) {
        Icon(painterResource(icon), label, tint = tint)
    }
}

@Composable
fun HeartButton(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = RoundButton(
    if (on) R.drawable.ic_heart else R.drawable.ic_heart_outline,
    if (on) "Remove from favourites" else "Add to favourites",
    modifier,
    if (on) Color(0xFFFF7FA8) else Color.White,
    onClick,
)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier, enabled, contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun Tab(text: String, on: Boolean, onClick: () -> Unit) {
    val dye = LocalDye.current
    Text(
        text,
        Modifier.clip(CircleShape).background(if (on) dye.accent else Color.Transparent).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        color = if (on) dye.ground else dye.ink,
        style = MaterialTheme.typography.titleMedium,
    )
}

/** Shared modal sheet for writing or editing a private handwritten memory note on any photo/video. */
@Composable
fun NoteEditorSheet(media: Media, existing: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var draft by remember(media.key) { mutableStateOf(existing) }
    val dye = LocalDye.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = dye.ground, contentColor = dye.ink) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Photo(media, Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text("Memory note", style = MaterialTheme.typography.titleLarge)
                    Text(Dates.long(media.date()), style = MaterialTheme.typography.bodyMedium, color = dye.ink.copy(alpha = 0.75f))
                }
            }
            if (draft.isNotBlank()) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(draft, color = Pencil, fontFamily = Hand, fontSize = 28.sp, lineHeight = 30.sp)
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 160) draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Write something to resurface later...") },
                maxLines = 3,
            )
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (existing.isNotEmpty()) {
                    TextButton({ onSave(""); onDismiss() }) { Text("Clear note") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onDismiss) { Text("Cancel") }
                MainButton("Save") { onSave(draft); onDismiss() }
            }
        }
    }
}

/** Shared modal sheet for rendering & sharing an offline Polaroid or Film Frame PNG keepsake. */
@Composable
fun ShareCardSheet(media: Media, note: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dye = LocalDye.current
    var busy by remember { mutableStateOf(false) }

    fun share(style: KeepsakeArt.Style) {
        if (busy) return
        busy = true
        scope.launch {
            KeepsakeArt(context).shareSingle(media, style, note)
            busy = false
            onDismiss()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = dye.ground, contentColor = dye.ink) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Share keepsake card", style = MaterialTheme.typography.titleLarge)
            Text("Rendered privately on your phone—nothing is uploaded.", style = MaterialTheme.typography.bodyMedium, color = dye.ink.copy(alpha = 0.75f))
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainButton(if (busy) "Rendering..." else "Polaroid print", Modifier.weight(1f), enabled = !busy) {
                    share(KeepsakeArt.Style.POLAROID)
                }
                OutlinedButton(
                    onClick = { share(KeepsakeArt.Style.FILM) },
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text("Film stamp", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
