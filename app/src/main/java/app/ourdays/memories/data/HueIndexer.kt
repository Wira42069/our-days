package app.ourdays.memories.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Cached dominant HSL colour of a memory, computed offline from a tiny thumbnail. */
data class HueInfo(val hue: Float, val sat: Float, val light: Float)

enum class ColorMood(val label: String, val swatchHex: Long, val dyeHue: Float, val dyeSat: Float) {
    ROSE("Sunset Rose", 0xFFE87DA2, 338f, 0.48f),
    AMBER("Warm Amber", 0xFFF0A75B, 32f, 0.50f),
    MOSS("Sage & Moss", 0xFF7CB889, 134f, 0.36f),
    OCEAN("Ocean Dusk", 0xFF66B2CC, 196f, 0.45f),
    INDIGO("Midnight Indigo", 0xFF8B84DB, 250f, 0.44f),
    PEARL("Soft Pearl", 0xFFD2C8D0, 320f, 0.10f);

    companion object {
        /** Classifies an HSL reading into a poetic colour mood. Pure Kotlin for JVM testing. */
        fun classify(info: HueInfo): ColorMood {
            if (info.sat < 0.14f) return PEARL
            val h = ((info.hue % 360f) + 360f) % 360f
            return when {
                h < 18f || h >= 310f -> ROSE
                h < 68f -> AMBER
                h < 162f -> MOSS
                h < 228f -> OCEAN
                else -> INDIGO
            }
        }
    }
}

/** Incrementally indexes dominant colours of photos in the background using tiny 64px thumbnails. */
class HueIndexer(private val context: Context, private val store: Store) {

    suspend fun indexMissing(pool: List<Media>, onBatch: (Map<String, HueInfo>) -> Unit) = withContext(Dispatchers.IO) {
        val known = store.hues().toMutableMap()
        val missing = pool.filter { it.key !in known }
        if (missing.isEmpty()) return@withContext
        val resolver = context.contentResolver
        val batch = mutableMapOf<String, HueInfo>()
        for (m in missing) {
            coroutineContext.ensureActive()
            val info = runCatching {
                val thumb = resolver.loadThumbnail(m.uri, Size(64, 64), null)
                val readable = if (thumb.config == Bitmap.Config.HARDWARE) thumb.copy(Bitmap.Config.ARGB_8888, false) else thumb
                val palette = Palette.from(readable).maximumColorCount(8).generate()
                val swatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch
                    ?: palette.mutedSwatch ?: palette.dominantSwatch
                if (swatch != null) HueInfo(swatch.hsl[0].coerceIn(0f, 360f), swatch.hsl[1], swatch.hsl[2])
                else HueInfo(328f, 0.05f, 0.5f)
            }.getOrDefault(HueInfo(328f, 0.05f, 0.5f))
            batch[m.key] = info
            known[m.key] = info
            if (batch.size >= 20) {
                store.saveHues(batch)
                onBatch(known.toMap())
                batch.clear()
            }
        }
        if (batch.isNotEmpty()) {
            store.saveHues(batch)
            onBatch(known.toMap())
        }
    }
}
