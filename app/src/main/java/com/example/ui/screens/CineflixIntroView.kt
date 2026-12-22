package com.example.ui.screens

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.min

/** Original CineFlix play-mark reveal, synchronized with the foreground animation clock. */
internal class CineflixIntroView(context: Context) : View(context) {
    var elapsed: Long = 0L
        set(value) {
            val next = value.coerceIn(0L, CineflixIntroTiming.DURATION)
            if (next == field) return
            field = next
            invalidate()
        }

    private val red = 0xFFE50914.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark = Path().apply {
        moveTo(105f, 12f)
        quadTo(96f, 8f, 96f, 20f)
        lineTo(96f, 100f)
        quadTo(96f, 112f, 107f, 106f)
        lineTo(170f, 69f)
        quadTo(184f, 60f, 170f, 51f)
        close()
    }
    private val cutout = Path().apply {
        moveTo(118f, 44f)
        quadTo(115f, 42f, 115f, 46f)
        lineTo(115f, 75f)
        quadTo(115f, 79f, 119f, 77f)
        lineTo(143f, 63f)
        quadTo(148f, 60f, 143f, 57f)
        close()
    }
    private val silhouette = Path(mark).apply { op(cutout, Path.Op.DIFFERENCE) }
    private val outlineMeasure = PathMeasure(mark, true)
    private val outlinePart = Path()
    private val sweep = Path().apply {
        moveTo(25f, 141f)
        cubicTo(94f, 183f, 211f, 172f, 248f, 116f)
    }
    private val sweepMeasure = PathMeasure(sweep, false)
    private val sweepPart = Path()
    private val ambient = RadialGradient(135f, 60f, 106f,
        intArrayOf(0x38E50914, 0x10E50914, 0x00E50914),
        floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP)
    private val flare = LinearGradient(37f, 178f, 233f, 178f,
        intArrayOf(0x00E50914, 0x55E50914, red, 0x55E50914, 0x00E50914),
        floatArrayOf(0f, .32f, .5f, .68f, 1f), Shader.TileMode.CLAMP)
    private val face = LinearGradient(100f, 10f, 169f, 110f,
        intArrayOf(red, red, 0xFFB50710.toInt()),
        floatArrayOf(0f, .65f, 1f), Shader.TileMode.CLAMP)
    private val font = Typeface.create("sans-serif", Typeface.BOLD)
    private fun phase(start: Long, end: Long): Float =
        ((elapsed * 4000f / CineflixIntroTiming.DURATION - start) / (end - start)).coerceIn(0f, 1f)
    private fun ease(value: Float) = value * value * (3f - 2f * value)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        if (width <= 0 || height <= 0) return

        val trace = ease(phase(80L, 1050L))
        val fill = ease(phase(880L, 1550L))
        val word = ease(phase(1550L, 2350L))
        val arc = ease(phase(1200L, 2450L))
        val arcFade = 1f - ease(phase(2350L, 2950L))
        val shine = ease(phase(2150L, 2700L)) * (1f - ease(phase(3100L, 3900L)))
        val scale = min(width * .76f / 270f, min(height * .58f / 185f, 1.25f * resources.displayMetrics.density))
        canvas.save()
        canvas.translate((width - 270f * scale) / 2f, (height - 185f * scale) / 2f)
        canvas.scale(scale, scale)

        paint.style = Paint.Style.FILL
        paint.shader = ambient
        paint.alpha = (255 * trace * (1f - .72f * ease(phase(2550L, 4000L)))).toInt()
        canvas.drawRect(0f, -42f, 270f, 177f, paint)
        paint.shader = null

        if (trace > 0f && fill < 1f) {
            outlinePart.reset()
            outlineMeasure.getSegment(0f, outlineMeasure.length * trace, outlinePart, true)
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = red
            // Layered translucent strokes create a smooth glow without a bitmap or software blur.
            val fade = 1f - .7f * fill
            for (i in 5 downTo 1) {
                paint.strokeWidth = i * 2.4f
                paint.alpha = (18 * fade).toInt()
                canvas.drawPath(outlinePart, paint)
            }
            paint.strokeWidth = 1.8f
            paint.alpha = (255 * fade).toInt()
            canvas.drawPath(outlinePart, paint)
        }

        if (fill > 0f) {
            paint.style = Paint.Style.FILL
            paint.shader = face
            paint.alpha = (255 * fill).toInt()
            canvas.drawPath(silhouette, paint)
            paint.shader = null
        }

        if (arc > 0f && arcFade > 0f) {
            sweepPart.reset()
            val length = sweepMeasure.length
            sweepMeasure.getSegment((arc - .58f).coerceAtLeast(0f) * length, arc * length, sweepPart, true)
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = red
            for (i in 5 downTo 1) {
                paint.strokeWidth = i * 2.1f
                paint.alpha = (20 * arcFade).toInt()
                canvas.drawPath(sweepPart, paint)
            }
            paint.strokeWidth = 1.8f
            paint.alpha = (240 * arcFade).toInt()
            canvas.drawPath(sweepPart, paint)
        }

        paint.style = Paint.Style.FILL
        paint.typeface = font
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 39f
        val cineWidth = paint.measureText("Cine")
        val flixWidth = paint.measureText("Flix")
        val x = (270f - cineWidth - flixWidth) / 2f
        val y = 151f + (1f - word) * 4f
        paint.color = Color.WHITE
        paint.alpha = (255 * word).toInt()
        canvas.drawText("Cine", x, y, paint)
        paint.color = red
        paint.alpha = (255 * word).toInt()
        canvas.drawText("Flix", x + cineWidth, y, paint)

        if (shine > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.shader = flare
            for (i in 4 downTo 1) {
                paint.strokeWidth = i * 2.4f
                paint.alpha = (20 * shine).toInt()
                canvas.drawLine(37f, 169f, 233f, 169f, paint)
            }
            paint.strokeWidth = 1.6f
            paint.alpha = (255 * shine).toInt()
            canvas.drawLine(37f, 169f, 233f, 169f, paint)
        }
        paint.shader = null
        paint.alpha = 255
        canvas.restore()
    }
}


internal object CineflixIntroTiming { const val DURATION = 2200L }
