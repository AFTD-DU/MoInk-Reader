package com.aftd.moink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.View
import android.os.Handler
import android.os.Looper
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Low-flash monochrome ripple transition for page changes.
 *
 * The previous page is gently displaced by concentric waves and fades into
 * the next page. It avoids full-screen white/black flashes and color effects.
 * E-ink refresh behavior is controlled by the device firmware, so the view
 * deliberately uses a short, low-contrast, discrete animation.
 */
class PageTurnView(context: Context) : View(context) {
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF171717.toInt()
        textSize = 22f
        typeface = Typeface.create("serif", Typeface.NORMAL)
        setSubpixelText(false)
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { isDither = false }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        color = 0xFF888888.toInt()
    }
    private var pageText = "请导入 EPUB、PDF 或 TXT 电子书"
    private var nightMode = false
    private var rippleEnabled = true
    private val lines = mutableListOf<String>()
    private val horizontalPadding = 28f
    private var currentBitmap: Bitmap? = null
    private var previousBitmap: Bitmap? = null
    private var rippleStep = 0
    private var rippleX = 0f
    private var rippleY = 0f
    private val totalSteps = 5
    private val handler = Handler(Looper.getMainLooper())
    private val frameTask = object : Runnable {
        override fun run() {
            if (rippleStep < totalSteps) {
                rippleStep++
                invalidate()
                if (rippleStep < totalSteps) handler.postDelayed(this, 84L)
                else {
                    previousBitmap?.recycle()
                    previousBitmap = null
                }
            }
        }
    }

    fun setRippleEnabled(enabled: Boolean) {
        rippleEnabled = enabled
        if (!enabled) finishRipple()
    }

    fun setRippleOrigin(x: Float, y: Float) {
        rippleX = x.coerceIn(0f, width.toFloat().coerceAtLeast(1f))
        rippleY = y.coerceIn(0f, height.toFloat().coerceAtLeast(1f))
    }

    fun setFontSize(size: Float) {
        textPaint.textSize = size.coerceIn(14f, 38f)
        rebuildLines()
        renderPageBitmap()
        invalidate()
    }

    fun setNightMode(enabled: Boolean) {
        nightMode = enabled
        textPaint.color = if (enabled) 0xFFEAEAEA.toInt() else 0xFF171717.toInt()
        wavePaint.color = if (enabled) 0xFF777777.toInt() else 0xFF999999.toInt()
        renderPageBitmap()
        invalidate()
    }

    fun showText(text: String, animateRipple: Boolean = false) {
        handler.removeCallbacks(frameTask)
        val old = currentBitmap
        pageText = text
        rebuildLines()
        renderPageBitmap()
        if (animateRipple && rippleEnabled && old != null && width > 0 && height > 0) {
            previousBitmap?.recycle()
            previousBitmap = old
            rippleStep = 0
            if (rippleX == 0f && rippleY == 0f) {
                rippleX = width * 0.5f
                rippleY = height * 0.5f
            }
            handler.post(frameTask)
        } else {
            old?.recycle()
            previousBitmap?.recycle()
            previousBitmap = null
            rippleStep = totalSteps
        }
        invalidate()
    }

    private fun rebuildLines() {
        lines.clear()
        val available = (width - horizontalPadding * 2).coerceAtLeast(80f)
        pageText.split('\n').forEach { paragraph ->
            if (paragraph.isEmpty()) {
                lines.add("")
            } else {
                var rest = paragraph
                while (rest.isNotEmpty()) {
                    val count = textPaint.breakText(rest, true, available, null).coerceAtLeast(1)
                    lines.add(rest.substring(0, count))
                    rest = rest.substring(count)
                }
            }
        }
    }

    private fun renderPageBitmap() {
        if (width <= 0 || height <= 0) return
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (nightMode) Color.BLACK else 0xFFF7F6F1.toInt())
        val lineHeight = textPaint.textSize * 1.65f
        val top = 32f
        val availableLines = ((height - top - 24f) / lineHeight).toInt().coerceAtLeast(1)
        var y = top + textPaint.textSize
        lines.take(availableLines).forEach { line ->
            canvas.drawText(line, horizontalPadding, y, textPaint)
            y += lineHeight
        }
        val old = currentBitmap
        currentBitmap = bitmap
        if (old !== previousBitmap) old?.recycle()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        handler.removeCallbacks(frameTask)
        previousBitmap?.recycle()
        previousBitmap = null
        rebuildLines()
        renderPageBitmap()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val background = if (nightMode) Color.BLACK else 0xFFF7F6F1.toInt()
        canvas.drawColor(background)
        val next = currentBitmap
        if (next != null) canvas.drawBitmap(next, 0f, 0f, null)
        val previous = previousBitmap
        if (previous != null && rippleStep < totalSteps) {
            drawRippleDistortion(canvas, previous)
        }
    }

    private fun drawRippleDistortion(canvas: Canvas, bitmap: Bitmap) {
        val progress = rippleStep.toFloat() / totalSteps
        val alpha = ((1f - progress) * 235f).toInt().coerceIn(0, 235)
        val columns = 18
        val rows = 28
        val vertices = FloatArray((columns + 1) * (rows + 1) * 2)
        val maxRadius = hypot(width.toFloat(), height.toFloat()).coerceAtLeast(1f)
        val amplitude = min(width, height) * 0.012f * (1f - progress)
        var index = 0
        for (row in 0..rows) {
            val y = height * row.toFloat() / rows
            for (column in 0..columns) {
                val x = width * column.toFloat() / columns
                val dx = x - rippleX
                val dy = y - rippleY
                val distance = hypot(dx, dy)
                val envelope = (1f - distance / maxRadius).coerceIn(0f, 1f)
                val phase = distance * 0.075f - progress * 8.5f
                val displacement = sin(phase) * amplitude * envelope
                val direction = if (distance < 1f) 0f else displacement / distance
                vertices[index++] = x + dx * direction
                vertices[index++] = y + dy * direction
            }
        }
        bitmapPaint.alpha = alpha
        canvas.drawBitmapMesh(bitmap, columns, rows, vertices, 0, null, 0, bitmapPaint)
        bitmapPaint.alpha = 255

        // Soft grayscale wavefronts; never invert the whole screen.
        val radius = progress * maxRadius * 0.78f
        val ringAlpha = ((1f - progress) * 72f).toInt().coerceIn(0, 72)
        wavePaint.alpha = ringAlpha
        for (ring in 0..2) {
            val r = radius - ring * 13f
            if (r > 0f) canvas.drawCircle(rippleX, rippleY, r, wavePaint)
        }
        wavePaint.alpha = 255
    }

    private fun finishRipple() {
        handler.removeCallbacks(frameTask)
        previousBitmap?.recycle()
        previousBitmap = null
        rippleStep = totalSteps
        invalidate()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(frameTask)
        previousBitmap?.recycle()
        currentBitmap?.recycle()
        previousBitmap = null
        currentBitmap = null
        super.onDetachedFromWindow()
    }
}
