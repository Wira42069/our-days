package app.ourdays.memories.ui

import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import app.ourdays.memories.daily.Stamp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Media
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale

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
    onReady: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val request = remember(media.uri, detail) { request(context, media, detail) }
    AsyncImage(
        request, describe(media), modifier, contentScale = scale, alignment = alignment,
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
            .padding(horizontal = 20.dp, vertical = 12.dp),
        color = if (on) dye.ground else dye.ink,
        style = MaterialTheme.typography.titleMedium,
    )
}
