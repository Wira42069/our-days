package app.ourdays.memories.ui

import android.graphics.Bitmap
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import app.ourdays.memories.R
import app.ourdays.memories.data.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The app's colours for the day, taken from the day's main picture. */
@Immutable
data class Dye(val ground: Color, val raised: Color, val ink: Color, val accent: Color)

fun dye(hue: Float, strength: Float): Dye {
    val s = if (strength < 0.08f) 0.05f else strength.coerceIn(0.28f, 0.55f)
    return Dye(
        ground = Color.hsl(hue, s, 0.19f),
        raised = Color.hsl(hue, s, 0.28f),
        ink = Color.hsl(hue, 0.30f, 0.95f),
        accent = Color.hsl(hue, if (strength < 0.08f) 0.05f else (s + 0.25f).coerceAtMost(0.75f), 0.78f),
    )
}

val PlainDye = dye(328f, 0.40f)

fun dyeFrom(bitmap: Bitmap): Dye {
    val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    val palette = Palette.from(readable).generate()
    val swatch = palette.vibrantSwatch ?: palette.darkVibrantSwatch ?: palette.lightVibrantSwatch
        ?: palette.mutedSwatch ?: palette.dominantSwatch ?: return PlainDye
    return dye(swatch.hsl[0].coerceIn(0f, 360f), swatch.hsl[1])
}

private val dyes = ConcurrentHashMap<String, Dye>()

/** The colours of one picture, worked out once from a small thumbnail. Null until ready. */
@Composable
fun rememberDye(media: Media?): Dye? {
    val resolver = LocalContext.current.contentResolver
    return produceState(media?.let { dyes[it.key] }, media?.key) {
        if (media == null) return@produceState
        value = dyes[media.key] ?: withContext(Dispatchers.IO) {
            runCatching { dyeFrom(resolver.loadThumbnail(media.uri, Size(160, 160), null)) }.getOrDefault(PlainDye)
        }.also { dyes[media.key] = it }
    }.value
}

val LocalDye = staticCompositionLocalOf { PlainDye }

val Display = FontFamily(Font(R.font.caprasimo))
val Hand = FontFamily(Font(R.font.reenie_beanie))

private val type = Typography().run {
    copy(
        displaySmall = TextStyle(fontFamily = Display, fontSize = 38.sp, lineHeight = 42.sp),
        headlineSmall = TextStyle(fontFamily = Display, fontSize = 24.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFamily = Display, fontSize = 20.sp, lineHeight = 26.sp),
    )
}

@Composable
fun DayTheme(target: Dye, content: @Composable () -> Unit) {
    @Composable
    fun shift(c: Color) = animateColorAsState(c, tween(900), label = "dye").value
    val now = Dye(shift(target.ground), shift(target.raised), shift(target.ink), shift(target.accent))
    val scheme = darkColorScheme(
        primary = now.accent, onPrimary = now.ground, primaryContainer = now.accent, onPrimaryContainer = now.ground,
        secondary = now.accent, onSecondary = now.ground, secondaryContainer = now.raised, onSecondaryContainer = now.ink,
        tertiary = now.accent, onTertiary = now.ground, tertiaryContainer = now.accent, onTertiaryContainer = now.ground,
        background = now.ground, onBackground = now.ink, surface = now.ground, onSurface = now.ink,
        surfaceVariant = now.raised, onSurfaceVariant = now.ink, surfaceContainer = now.raised,
        surfaceContainerHigh = now.raised, surfaceContainerHighest = now.raised, surfaceContainerLow = now.ground,
        outline = now.ink.copy(alpha = 0.6f), outlineVariant = now.ink.copy(alpha = 0.25f),
    )
    MaterialTheme(scheme, typography = type) {
        CompositionLocalProvider(LocalDye provides now, LocalContentColor provides now.ink, content = content)
    }
}

/** A softly breathing radial ambient aura tinted by [LocalDye], giving screens living atmospheric depth. */
@Composable
fun AmbientAura(modifier: Modifier = Modifier, intensity: Float = 0.28f) {
    val dye = LocalDye.current
    val transition = rememberInfiniteTransition(label = "aura")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "auraDrift",
    )
    Canvas(modifier.fillMaxSize()) {
        val c1 = Offset(size.width * (0.22f + 0.56f * drift), size.height * (0.16f + 0.14f * (1f - drift)))
        val c2 = Offset(size.width * (0.78f - 0.52f * drift), size.height * (0.78f - 0.18f * drift))
        drawCircle(
            Brush.radialGradient(listOf(dye.accent.copy(alpha = intensity), Color.Transparent), c1, size.maxDimension * 0.65f),
            radius = size.maxDimension * 0.65f,
            center = c1,
        )
        drawCircle(
            Brush.radialGradient(listOf(dye.raised.copy(alpha = intensity * 1.15f), Color.Transparent), c2, size.maxDimension * 0.58f),
            radius = size.maxDimension * 0.58f,
            center = c2,
        )
    }
}
