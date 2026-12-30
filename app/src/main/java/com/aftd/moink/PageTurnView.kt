package com.aftd.moink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.View
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Monochrome ripple page transition.
 * E-ink mode uses fewer, gentler frames; panel refresh is still controlled by
 * the device firmware and cannot be forced into a universal animation mode.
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
        strokeWidth = 1.0f
        color = 0xFF999999.toInt()
    }
    private var pageText = "请导入 EPUB、PDF 或 TXT 电子书"
    private var nightMode = false
    private var rippleEnabled = true
    private var einkMode = true
    private val lines = mutableListOf<String>()
    private val horizontalPadding = 28f
    private var currentBitmap: Bitmap? = null
    private var previousBitmap: Bitmap? = null
    private var rippleStep = 0
    private var activeSteps = 3
    private var rippleX = 0f
    private var rippleY = 0f
    private val handler = Handler(Looper.getMainLooper())
    private val frameTask = object : Runnable {
        override fun run() {
            if (rippleStep < activeSteps) {
                rippleStep++
                invalidate()
                if (rippleStep < activeSteps) handler.postDelayed(this, if (einkMode) 135L else 70L)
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

    fun setEinkMode(enabled: Boolean) {
        einkMode = enabled
        activeSteps = if (enabled) 3 else 7
        wavePaint.strokeWidth = if (enabled) 0.8f else 1.4f
    }

    fun setRippleOrigin(x: Float, y: Float) {
        rippleX = x.coerceIn(0f, width.toFloat().coerceAtLeast(1f))
        rippleY = y.coerceIn(0f, height.toFloat().coerceAtLeast(1f))
    }

    fun setFontSize(size: Float) {
        textPaint.textSize = size.coerceIn(14f, 38f)
        rebuildLines()
        replaceCurrent(renderTextBitmap(), false)
    }

    fun setNightMode(enabled: Boolean) {
        nightMode = enabled
        textPaint.color = if (enabled) 0xFFEAEAEA.toInt() else 0xFF171717.toInt()
        wavePaint.color = if (enabled) 0xFF777777.toInt() else 0xFF999999.toInt()
        if (width > 0 && height > 0) replaceCurrent(renderTextBitmap(), false)
        invalidate()
    }

    fun showText(text: String, animateRipple: Boolean = false) {
        pageText = text
        rebuildLines()
        replaceCurrent(renderTextBitmap(), animateRipple)
    }

    /** Displays a rendered PDF page through the same ripple transition. */
    fun showBitmap(source: Bitmap, animateRipple: Boolean = false) {
        if (width <= 0 || height <= 0) return
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        val owned = if (scaled === source) source.copy(Bitmap.Config.ARGB_8888, false) else scaled
        replaceCurrent(owned, animateRipple)
    }

    private fun replaceCurrent(next: Bitmap?, animate: Boolean) {
        if (next == null) return
        handler.removeCallbacks(frameTask)
        val old = currentBitmap
        currentBitmap = next
        previousBitmap?.recycle()
        previousBitmap = null
        if (animate && rippleEnabled && old != null && width > 0 && height > 0) {
            previousBitmap = old
            activeSteps = if (einkMode) 3 else 7
            rippleStep = 0
            if (rippleX == 0f && rippleY == 0f) {
                rippleX = width * 0.5f
                rippleY = height * 0.5f
            }
            handler.post(frameTask)
        } else {
            old?.recycle()
            rippleStep = activeSteps
        }
        invalidate()
    }

    private fun rebuildLines() {
        lines.clear()
        val available = (width - horizontalPadding * 2).coerceAtLeast(80f)
        pageText.split('\n').forEach { paragraph ->
            if (paragraph.isEmpty()) lines.add("")
            else {
                var rest = paragraph
                while (rest.isNotEmpty()) {
                    val count = textPaint.breakText(rest, true, available, null).coerceAtLeast(1)
                    lines.add(rest.substring(0, count))
                    rest = rest.substring(count)
                }
            }
        }
    }

    private fun renderTextBitmap(): Bitmap? {
        if (width <= 0 || height <= 0) return null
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
        return bitmap
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        handler.removeCallbacks(frameTask)
        previousBitmap?.recycle()
        previousBitmap = null
        currentBitmap?.recycle()
        currentBitmap = null
        rebuildLines()
        currentBitmap = renderTextBitmap()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(if (nightMode) Color.BLACK else 0xFFF7F6F1.toInt())
        currentBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        previousBitmap?.let { if (rippleStep < activeSteps) drawRippleDistortion(canvas, it) }
    }

    private fun drawRippleDistortion(canvas: Canvas, bitmap: Bitmap) {
        val progress = rippleStep.toFloat() / activeSteps.coerceAtLeast(1)
        val alpha = ((1f - progress) * 235f).toInt().coerceIn(0, 235)
        val columns = if (einkMode) 12 else 20
        val rows = if (einkMode) 18 else 30
        val vertices = FloatArray((columns + 1) * (rows + 1) * 2)
        val maxRadius = hypot(width.toFloat(), height.toFloat()).coerceAtLeast(1f)
        val amplitudeFactor = if (einkMode) 0.0055f else 0.013f
        val amplitude = min(width, height) * amplitudeFactor * (1f - progress)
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

        val radius = progress * maxRadius * 0.78f
        wavePaint.alpha = ((1f - progress) * if (einkMode) 38f else 72f).toInt().coerceIn(0, 72)
        val rings = if (einkMode) 2 else 3
        for (ring in 0 until rings) {
            val r = radius - ring * if (einkMode) 18f else 13f
            if (r > 0f) canvas.drawCircle(rippleX, rippleY, r, wavePaint)
        }
        wavePaint.alpha = 255
    }

    private fun finishRipple() {
        handler.removeCallbacks(frameTask)
        previousBitmap?.recycle()
        previousBitmap = null
        rippleStep = activeSteps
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
