package app.ourdays.memories.daily

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import app.ourdays.memories.R
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Media
import app.ourdays.memories.ui.dyeFrom
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Draws the widget as one picture, so its frame can be anything and looks the same on every launcher. */
class WidgetArt(private val context: Context) {
    enum class Style { PRINT, FULL, CARD, STRIP }

    private val hand = ResourcesCompat.getFont(context, R.font.reenie_beanie)

    fun draw(photos: List<Media>, index: Int, width: Int, height: Int, today: LocalDate): Bitmap? {
        val wanted = Style.entries[(today.toEpochDay() % Style.entries.size).toInt()]
        val shape = width.toFloat() / height
        val main = photos[index % photos.size]
        val style = when {
            wanted == Style.STRIP && (photos.size < 3 || shape in 0.65f..1.6f) -> Style.FULL
            // An upright photo in a wide widget would lose its faces, so show three side by side.
            (wanted == Style.FULL || wanted == Style.CARD) && shape > 1.6f && main.aspect < 1f && photos.size >= 3 -> Style.STRIP
            else -> wanted
        }
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)
        val ok = when (style) {
            Style.PRINT -> print(canvas, main, w, h, unit, today, tilt = if (index % 2 == 0) -4f else 3.5f)
            Style.FULL -> full(canvas, main, RectF(0f, 0f, w, h), unit)
            Style.CARD -> card(canvas, main, w, h, unit, today)
            Style.STRIP -> strip(canvas, List(3) { photos[(index + it) % photos.size] }, w, h, unit)
        }
        return out.takeIf { ok }
    }

    private fun print(canvas: Canvas, m: Media, w: Float, h: Float, unit: Float, today: LocalDate, tilt: Float): Boolean {
        val pad = unit * 0.07f
        val caption = unit * 0.17f
        val edge = unit * 0.045f
        val side = min(w - 2 * pad, h - 2 * pad)
        val paper = if (w >= h) {
            val pw = min(w - 2 * pad, (side - caption) * 1.35f)
            RectF((w - pw) / 2, pad, (w + pw) / 2, h - pad)
        } else {
            val ph = min(h - 2 * pad, side * 1.3f)
            RectF(pad, (h - ph) / 2, w - pad, (h + ph) / 2)
        }
        val window = RectF(paper.left + edge, paper.top + edge, paper.right - edge, paper.bottom - caption)
        canvas.save()
        canvas.rotate(tilt, w / 2, h / 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBF9FA.toInt()
            setShadowLayer(unit * 0.03f, 0f, unit * 0.012f, 0x66000000)
        }
        canvas.drawRoundRect(paper, unit * 0.012f, unit * 0.012f, paint)
        val ok = photo(canvas, m, window, 0f)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF33272E.toInt()
            typeface = hand
            textAlign = Paint.Align.CENTER
        }
        fit(text, Dates.ago(m.date(), today), caption * 0.95f, window.width())
        canvas.drawText(Dates.ago(m.date(), today), paper.centerX(), paper.bottom - caption * 0.3f, text)
        canvas.restore()
        return ok
    }

    private fun full(canvas: Canvas, m: Media, box: RectF, unit: Float): Boolean {
        val ok = photo(canvas, m, box, unit * 0.12f)
        stamp(canvas, m, box, unit * 0.085f, unit * 0.09f)
        return ok
    }

    private fun card(canvas: Canvas, m: Media, w: Float, h: Float, unit: Float, today: LocalDate): Boolean {
        val bitmap = decode(m, max(w, h).toInt()) ?: return false
        val dye = dyeFrom(bitmap)
        val band = unit * 0.24f
        val round = unit * 0.12f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dye.accent.toArgb() }
        canvas.drawRoundRect(RectF(0f, 0f, w, h), round, round, paint)
        val gap = unit * 0.045f
        photo(canvas, bitmap, RectF(gap, gap, w - gap, h - band), round - gap)
        val words = Dates.ago(m.date(), today)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dye.ground.toArgb()
            typeface = ResourcesCompat.getFont(context, R.font.caprasimo)
            textAlign = Paint.Align.CENTER
        }
        fit(text, words, band * 0.5f, w - unit * 0.2f)
        canvas.drawText(words, w / 2, h - band / 2 + text.textSize * 0.33f, text)
        return true
    }

    private fun strip(canvas: Canvas, three: List<Media>, w: Float, h: Float, unit: Float): Boolean {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFBF9FA.toInt() }
        canvas.drawRoundRect(RectF(0f, 0f, w, h), unit * 0.05f, unit * 0.05f, paint)
        val gap = unit * 0.05f
        val across = w >= h
        val cell = ((if (across) w else h) - gap * 4) / 3
        return three.mapIndexed { i, m ->
            val at = gap + i * (cell + gap)
            photo(canvas, m, if (across) RectF(at, gap, at + cell, h - gap) else RectF(gap, at, w - gap, at + cell), 0f)
        }.any { it }
    }

    private fun stamp(canvas: Canvas, m: Media, box: RectF, size: Float, margin: Float) {
        val text = Dates.stamp(m.date())
        Stamp.draw(canvas, text, box.right - margin - Stamp.width(text, size), box.bottom - margin - size, size)
    }

    private fun fit(paint: Paint, text: String, size: Float, room: Float) {
        paint.textSize = size
        val wide = paint.measureText(text)
        if (wide > room) paint.textSize = size * room / wide
    }

    private fun photo(canvas: Canvas, m: Media, box: RectF, radius: Float): Boolean {
        val bitmap = decode(m, max(box.width(), box.height()).toInt()) ?: return false
        photo(canvas, bitmap, box, radius)
        return true
    }

    /** Fills [box], keeping the upper part of tall pictures, where faces usually are. */
    private fun photo(canvas: Canvas, bitmap: Bitmap, box: RectF, radius: Float) {
        val scale = max(box.width() / bitmap.width, box.height() / bitmap.height)
        val dx = box.left + (box.width() - bitmap.width * scale) / 2
        val dy = box.top + (box.height() - bitmap.height * scale) * 0.32f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(dx, dy) })
            }
        }
        canvas.drawPath(Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) }, paint)
    }

    /** Decodes so the shorter side is about [size], which is enough to fill a box that large. */
    private fun decode(m: Media, size: Int): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, m.uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = size.toFloat() / min(info.size.width, info.size.height)
            if (scale < 1f) decoder.setTargetSize(
                max(1, (info.size.width * scale).toInt()),
                max(1, (info.size.height * scale).toInt()),
            )
        }
    }.getOrNull()
}
