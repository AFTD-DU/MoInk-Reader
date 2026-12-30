package com.aftd.moink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** High-contrast reading surface for monochrome e-paper displays. */
class PageTurnView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF171717.toInt()
        textSize = 23f
        typeface = Typeface.SERIF
    }
    private var pageText = "请导入 EPUB、PDF 或 TXT 电子书"
    private val lines = mutableListOf<String>()

    fun showText(text: String) {
        pageText = text
        rebuildLines()
        invalidate()
    }

    private fun rebuildLines() {
        lines.clear()
        pageText.split('\n').forEach { paragraph ->
            if (paragraph.isEmpty()) lines.add("")
            else paragraph.chunked(18).forEach { lines.add(it) }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFFF7F6F1.toInt())
        var y = 56f
        val lineHeight = paint.textSize * 1.75f
        val visible = ((height - 90) / lineHeight).toInt().coerceAtLeast(1)
        lines.take(visible).forEach { line ->
            canvas.drawText(line, 34f, y, paint)
            y += lineHeight
        }
    }
}
