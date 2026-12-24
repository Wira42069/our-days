package app.ourdays.memories.daily

import android.graphics.Canvas
import android.graphics.Paint

/** The glowing seven-segment date that film cameras burned into the corner of a print. */
object Stamp {
    const val COLOR = 0xFFFFA64D.toInt()

    // Segments a to g: top, top right, bottom right, bottom, bottom left, top left, middle.
    private val digits = arrayOf("abcdef", "bc", "abged", "abgcd", "fgbc", "afgcd", "afgedc", "abc", "abcdefg", "abcdfg")

    private fun advance(c: Char) = when (c) {
        ' ' -> 0.42f
        '\'', ':' -> 0.30f
        else -> 0.74f
    }

    fun width(text: String, h: Float): Float = text.sumOf { advance(it).toDouble() }.toFloat() * h + 0.06f * h

    fun draw(canvas: Canvas, text: String, left: Float, top: Float, h: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = h * 0.13f
            strokeCap = Paint.Cap.ROUND
        }
        paint.color = 0x66000000
        paint.setShadowLayer(h * 0.35f, 0f, 0f, 0xAA000000.toInt())
        stroke(canvas, text, left, top, h, paint)
        paint.color = COLOR
        paint.setShadowLayer(h * 0.22f, 0f, 0f, 0xCCFF5A1F.toInt())
        stroke(canvas, text, left, top, h, paint)
    }

    private fun stroke(canvas: Canvas, text: String, left: Float, top: Float, h: Float, paint: Paint) {
        val inset = h * 0.07f
        val gap = h * 0.10f
        val w = h * 0.50f
        var x = left + inset
        val y0 = top + inset
        val y2 = top + h - inset
        val y1 = (y0 + y2) / 2
        for (c in text) {
            when (c) {
                '\'' -> canvas.drawLine(x + h * 0.06f, y0, x + h * 0.06f, y0 + h * 0.2f, paint)
                ':' -> {
                    canvas.drawPoint(x + h * 0.06f, y0 + h * 0.25f, paint)
                    canvas.drawPoint(x + h * 0.06f, y2 - h * 0.25f, paint)
                }
                in '0'..'9' -> digits[c - '0'].forEach { s ->
                    when (s) {
                        'a' -> canvas.drawLine(x + gap, y0, x + w - gap, y0, paint)
                        'g' -> canvas.drawLine(x + gap, y1, x + w - gap, y1, paint)
                        'd' -> canvas.drawLine(x + gap, y2, x + w - gap, y2, paint)
                        'f' -> canvas.drawLine(x, y0 + gap, x, y1 - gap, paint)
                        'b' -> canvas.drawLine(x + w, y0 + gap, x + w, y1 - gap, paint)
                        'e' -> canvas.drawLine(x, y1 + gap, x, y2 - gap, paint)
                        'c' -> canvas.drawLine(x + w, y1 + gap, x + w, y2 - gap, paint)
                    }
                }
            }
            x += advance(c) * h
        }
    }
}
