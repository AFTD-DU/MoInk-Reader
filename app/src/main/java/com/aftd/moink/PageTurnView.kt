package com.aftd.moink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** Clean, responsive text page for monochrome and conventional Android displays. */
class PageTurnView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF171717.toInt()
        textSize = 22f
        typeface = Typeface.create("serif", Typeface.NORMAL)
        setSubpixelText(true)
    }
    private var pageText = "请导入 EPUB、PDF 或 TXT 电子书"
    private var nightMode = false
    private val lines = mutableListOf<String>()
    private val horizontalPadding = 28f

    fun setFontSize(size: Float) {
        paint.textSize = size.coerceIn(14f, 38f)
        rebuildLines()
        invalidate()
    }

    fun setNightMode(enabled: Boolean) {
        nightMode = enabled
        paint.color = if (enabled) 0xFFEAEAEA.toInt() else 0xFF171717.toInt()
        invalidate()
    }

    fun showText(text: String) {
        pageText = text
        rebuildLines()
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
                    val count = paint.breakText(rest, true, available, null).coerceAtLeast(1)
                    lines.add(rest.substring(0, count))
                    rest = rest.substring(count)
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildLines()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(if (nightMode) 0xFF101010.toInt() else 0xFFF7F6F1.toInt())
        val lineHeight = paint.textSize * 1.65f
        val top = 32f
        val availableLines = ((height - top - 24f) / lineHeight).toInt().coerceAtLeast(1)
        var y = top + paint.textSize
        lines.take(availableLines).forEach { line ->
            canvas.drawText(line, horizontalPadding, y, paint)
            y += lineHeight
        }
    }
}
