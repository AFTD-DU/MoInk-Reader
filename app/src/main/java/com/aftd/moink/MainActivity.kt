package com.aftd.moink

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var titleView: TextView
    private lateinit var pageView: PageTurnView
    private lateinit var pdfView: ImageView
    private lateinit var statusView: TextView
    private var book: LoadedBook? = null
    private var sectionIndex = 0
    private var textPageIndex = 0
    private var pdfPage = 0
    private var currentBitmap: Bitmap? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 14)
            setBackgroundColor(0xFFF7F6F1.toInt())
        }
        titleView = TextView(this).apply { text = "墨韵翻页"; textSize = 24f; setTextColor(0xFF111111.toInt()) }
        statusView = TextView(this).apply {
            text = "支持 EPUB · PDF · TXT（无 DRM）"
            textSize = 13f
            setTextColor(0xFF555555.toInt())
            setPadding(0, 6, 0, 12)
        }
        val open = Button(this).apply { text = "导入电子书"; setOnClickListener { chooseBook() } }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val prev = Button(this).apply { text = "上一页"; setOnClickListener { turn(-1) } }
        val next = Button(this).apply { text = "下一页"; setOnClickListener { turn(1) } }
        nav.addView(prev, LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(next, LinearLayout.LayoutParams(0, -2, 1f))
        pageView = PageTurnView(this)
        pdfView = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
        }
        root.addView(titleView)
        root.addView(statusView)
        root.addView(open)
        root.addView(pageView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(pdfView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(nav)
        setContentView(root)
    }

    private fun chooseBook() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/epub+zip", "application/pdf", "text/plain", "application/octet-stream"))
        }
        startActivityForResult(intent, REQUEST_OPEN)
    }

    @Deprecated("Legacy callback kept for compatibility with the minimum SDK")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                try {
                    val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    if (flags != 0) contentResolver.takePersistableUriPermission(uri, flags)
                } catch (_: Exception) { }
                closeBook()
                book = BookLoader.load(contentResolver, uri)
                sectionIndex = 0
                textPageIndex = 0
                pdfPage = 0
                displayCurrent()
            } catch (e: Exception) {
                Toast.makeText(this, "打开失败：" + (e.message ?: "文件无法解析"), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun turn(delta: Int) {
        when (val current = book) {
            is LoadedBook.TextBook -> {
                val pages = current.sections[sectionIndex].chunked(TEXT_CHARS_PER_PAGE).ifEmpty { listOf("") }
                if (delta > 0) {
                    if (textPageIndex < pages.lastIndex) textPageIndex++
                    else if (sectionIndex < current.sections.lastIndex) { sectionIndex++; textPageIndex = 0 }
                } else {
                    if (textPageIndex > 0) textPageIndex--
                    else if (sectionIndex > 0) {
                        sectionIndex--
                        textPageIndex = current.sections[sectionIndex].chunked(TEXT_CHARS_PER_PAGE).lastIndex.coerceAtLeast(0)
                    }
                }
                displayCurrent()
            }
            is LoadedBook.PdfBook -> {
                pdfPage = (pdfPage + delta).coerceIn(0, (current.renderer.pageCount - 1).coerceAtLeast(0))
                displayCurrent()
            }
            null -> Toast.makeText(this, "请先导入一本书", Toast.LENGTH_SHORT).show()
        }
    }

    private fun displayCurrent() {
        when (val current = book) {
            is LoadedBook.TextBook -> {
                pageView.visibility = View.VISIBLE
                pdfView.visibility = View.GONE
                titleView.text = current.title
                val pages = current.sections[sectionIndex].chunked(TEXT_CHARS_PER_PAGE).ifEmpty { listOf("") }
                textPageIndex = textPageIndex.coerceIn(0, pages.lastIndex)
                pageView.showText(pages[textPageIndex])
                statusView.text = current.format + " · 第 " + (sectionIndex + 1) + "/" + current.sections.size +
                    " 章 · " + (textPageIndex + 1) + "/" + pages.size + " 页"
            }
            is LoadedBook.PdfBook -> {
                pageView.visibility = View.GONE
                pdfView.visibility = View.VISIBLE
                titleView.text = current.title
                if (current.renderer.pageCount > 0) {
                    val page = current.renderer.openPage(pdfPage)
                    val width = (page.width * 1.5f).toInt().coerceAtLeast(1)
                    val height = (page.height * 1.5f).toInt().coerceAtLeast(1)
                    currentBitmap?.recycle()
                    currentBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    currentBitmap?.eraseColor(android.graphics.Color.WHITE)
                    page.render(currentBitmap!!, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pdfView.setImageBitmap(currentBitmap)
                    page.close()
                }
                statusView.text = "PDF · " + (pdfPage + 1) + "/" + current.renderer.pageCount + " 页"
            }
            null -> Unit
        }
    }

    private fun closeBook() {
        currentBitmap?.recycle()
        currentBitmap = null
        (book as? LoadedBook.PdfBook)?.let { it.renderer.close(); it.descriptor.close() }
        book = null
    }

    override fun onDestroy() {
        closeBook()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN = 701
        private const val TEXT_CHARS_PER_PAGE = 180
    }
}
