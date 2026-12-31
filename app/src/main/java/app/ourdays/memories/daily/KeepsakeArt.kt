package app.ourdays.memories.daily

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.ourdays.memories.R
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Media
import app.ourdays.memories.ui.dyeFrom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Renders offline Polaroid, Film Frame, and 4-cut Photo Booth keepsake PNGs and shares via FileProvider. */
class KeepsakeArt(private val context: Context) {
    enum class Style { POLAROID, FILM }

    private val hand by lazy { ResourcesCompat.getFont(context, R.font.reenie_beanie) }
    private val display by lazy { ResourcesCompat.getFont(context, R.font.caprasimo) }

    suspend fun shareSingle(media: Media, style: Style, note: String?) = withContext(Dispatchers.IO) {
        val bitmap = when (style) {
            Style.POLAROID -> drawPolaroid(media, note)
            Style.FILM -> drawFilm(media)
        } ?: return@withContext
        shareBitmap(bitmap, "our-days-${style.name.lowercase()}-${System.currentTimeMillis()}.png")
    }

    suspend fun shareStrip(items: List<Media>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val bitmap = drawBoothStrip(items.take(4)) ?: return@withContext
        shareBitmap(bitmap, "our-days-strip-${System.currentTimeMillis()}.png")
    }

    private fun drawPolaroid(m: Media, note: String?): Bitmap? {
        val source = decode(m, 1200) ?: return null
        val dye = dyeFrom(source)
        val w = 1080
        val h = 1350
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Warm dyed backdrop gradient.
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), dye.ground.toArgb(), dye.raised.toArgb(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        // Slightly tilted Polaroid paper card.
        val paper = RectF(104f, 118f, w - 104f, h - 118f)
        canvas.save()
        canvas.rotate(-2.2f, w / 2f, h / 2f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBF9FA.toInt()
            setShadowLayer(44f, 0f, 18f, 0x77000000)
        }
        canvas.drawRoundRect(paper, 14f, 14f, cardPaint)

        val inset = 48f
        val window = RectF(paper.left + inset, paper.top + inset, paper.right - inset, paper.bottom - 220f)
        drawPhoto(canvas, source, window, 4f)

        val stampText = Dates.stamp(m.date())
        val stampH = 34f
        Stamp.draw(canvas, stampText, window.right - 28f - Stamp.width(stampText, stampH), window.bottom - 28f - stampH, stampH)

        val caption = note?.takeIf { it.isNotBlank() } ?: Dates.long(m.date())
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF33272E.toInt()
            typeface = hand
            textAlign = Paint.Align.CENTER
        }
        fitText(textPaint, caption, 84f, window.width() - 24f)
        canvas.drawText(caption, paper.centerX(), paper.bottom - 104f, textPaint)

        if (!note.isNullOrBlank()) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x9933272E.toInt()
                typeface = display
                textAlign = Paint.Align.CENTER
                textSize = 26f
            }
            canvas.drawText(Dates.long(m.date()), paper.centerX(), paper.bottom - 42f, subPaint)
        }
        canvas.restore()
        return out
    }

    private fun drawFilm(m: Media): Bitmap? {
        val source = decode(m, 1600) ?: return null
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, 0f, 0f, null)
        val unit = min(w, h).toFloat()
        val stampText = Dates.stamp(m.date())
        val stampH = unit * 0.048f
        val margin = unit * 0.055f
        Stamp.draw(canvas, stampText, w - margin - Stamp.width(stampText, stampH), h - margin - stampH, stampH)
        return out
    }

    private fun drawBoothStrip(items: List<Media>): Bitmap? {
        val decoded = items.mapNotNull { m -> decode(m, 760)?.let { m to it } }
        if (decoded.isEmpty()) return null
        val dye = dyeFrom(decoded.first().second)
        val w = 820
        val frameW = 580f
        val frameH = 420f
        val gap = 28f
        val stripPad = 40f
        val footerH = 140f
        val stripH = stripPad + decoded.size * frameH + (decoded.size - 1) * gap + footerH
        val h = (stripH + 140f).toInt()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), dye.ground.toArgb(), dye.raised.toArgb(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val stripLeft = (w - (frameW + stripPad * 2)) / 2f
        val stripTop = 70f
        val stripRect = RectF(stripLeft, stripTop, stripLeft + frameW + stripPad * 2, stripTop + stripH)
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBF9FA.toInt()
            setShadowLayer(42f, 0f, 16f, 0x77000000)
        }
        canvas.drawRoundRect(stripRect, 18f, 18f, paperPaint)

        decoded.forEachIndexed { idx, (m, bmp) ->
            val top = stripTop + stripPad + idx * (frameH + gap)
            val box = RectF(stripLeft + stripPad, top, stripLeft + stripPad + frameW, top + frameH)
            drawPhoto(canvas, bmp, box, 4f)
            val st = Dates.stamp(m.date())
            Stamp.draw(canvas, st, box.right - 20f - Stamp.width(st, 22f), box.bottom - 18f - 22f, 22f)
        }

        val label = "Our Days · ${Dates.shortDate(LocalDate.now())}"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF33272E.toInt()
            typeface = hand
            textAlign = Paint.Align.CENTER
        }
        fitText(textPaint, label, 64f, frameW)
        canvas.drawText(label, stripRect.centerX(), stripRect.bottom - 52f, textPaint)
        return out
    }

    private suspend fun shareBitmap(bitmap: Bitmap, filename: String) {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        // Clean previous temporary share cards so cache stays tiny.
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000L) it.delete() }
        val file = File(dir, filename)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 96, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Share memory").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
    }

    private fun drawPhoto(canvas: Canvas, bitmap: Bitmap, box: RectF, radius: Float) {
        val scale = max(box.width() / bitmap.width, box.height() / bitmap.height)
        val dx = box.left + (box.width() - bitmap.width * scale) / 2f
        val dy = box.top + (box.height() - bitmap.height * scale) * 0.32f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(dx, dy) })
            }
        }
        canvas.drawPath(Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }, paint)
    }

    private fun fitText(paint: Paint, text: String, maxSp: Float, room: Float) {
        paint.textSize = maxSp
        val measured = paint.measureText(text)
        if (measured > room && measured > 0f) paint.textSize = maxSp * room / measured
    }

    private fun decode(m: Media, size: Int): Bitmap? = runCatching {
        if (m.isVideo) {
            context.contentResolver.loadThumbnail(m.uri, android.util.Size(size, size), null)
                .let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        } else {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, m.uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = size.toFloat() / min(info.size.width, info.size.height)
                if (scale < 1f) decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
            }
        }
    }.getOrNull()
}
