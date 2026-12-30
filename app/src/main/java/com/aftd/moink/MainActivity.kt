package com.aftd.moink

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

class MainActivity : Activity() {
    private lateinit var titleView: TextView
    private lateinit var statusView: TextView
    private lateinit var pageView: PageTurnView
    private lateinit var pdfView: ImageView
    private lateinit var pageNumber: TextView
    private lateinit var root: LinearLayout
    private lateinit var refreshEngine: RefreshEngine
    private var book: LoadedBook? = null
    private var currentUri: Uri? = null
    private var sectionIndex = 0
    private var textPageIndex = 0
    private var pdfPage = 0
    private var currentBitmap: Bitmap? = null
    private val prefs by lazy { getSharedPreferences("moink_reader", MODE_PRIVATE) }
    private var fontSize = 22f
    private var nightMode = false
    private var rippleEnabled = true
    private var einkMode = true
    private var touchX = 0f
    private var touchY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fontSize = prefs.getFloat("font_size", 22f)
        nightMode = prefs.getBoolean("night_mode", false)
        rippleEnabled = prefs.getBoolean("ripple_enabled", true)
        einkMode = prefs.getBoolean("eink_mode", true)
        refreshEngine = RefreshEngine(this)
        buildUi()
        handleLaunchIntent(intent)
        updateEmptyState()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 10)
            setBackgroundColor(if (nightMode) Color.BLACK else 0xFFF7F6F1.toInt())
        }
        titleView = TextView(this).apply {
            text = "墨浪 · 水波纹翻页 v1.4.0"
            textSize = 23f
            setTextColor(if (nightMode) Color.WHITE else Color.BLACK)
            gravity = Gravity.CENTER_VERTICAL
        }
        statusView = TextView(this).apply {
            text = "EPUB · PDF · TXT    |    当前版本 1.4.0"
            textSize = 12f
            setTextColor(if (nightMode) 0xFFBBBBBB.toInt() else 0xFF555555.toInt())
            setPadding(0, 3, 0, 8)
        }
        val top = row(
            button("导入", ::chooseBook),
            button("书架", ::showShelf),
            button("书签", ::showBookmarks),
            button("搜索", ::searchBook),
            button("刷新", ::showRefreshSettings),
            button("设置", ::showSettings)
        )
        pageView = PageTurnView(this).apply {
            setFontSize(fontSize)
            setNightMode(nightMode)
            setRippleEnabled(rippleEnabled)
            setEinkMode(einkMode)
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { touchX = event.x; touchY = event.y; true }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.x - touchX
                        val dy = event.y - touchY
                        if (abs(dx) > 48 && abs(dx) > abs(dy)) { pageView.setRippleOrigin(event.x, event.y); turn(if (dx < 0) 1 else -1) }
                        else if (abs(dx) < 12 && abs(dy) < 12) {
                            if (event.x > width * 0.62f) { pageView.setRippleOrigin(event.x, event.y); turn(1) } else if (event.x < width * 0.38f) { pageView.setRippleOrigin(event.x, event.y); turn(-1) }
                        }
                        true
                    }
                    else -> true
                }
            }
        }
        pdfView = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
            setBackgroundColor(Color.WHITE)
        }
        val bottom = row(
            button("上一页") { turn(-1) },
            button("下一页") { turn(1) }
        )
        pageNumber = TextView(this).apply {
            text = "尚未打开书籍"
            gravity = Gravity.CENTER
            textSize = 12f
            setPadding(0, 6, 0, 2)
            setTextColor(if (nightMode) Color.WHITE else Color.DKGRAY)
        }
        root.addView(titleView)
        root.addView(statusView)
        root.addView(top)
        root.addView(pageView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(pdfView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottom)
        root.addView(pageNumber)
        setContentView(root)
    }

    private fun row(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        views.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
    }

    private fun button(label: String, action: () -> Unit): Button =
        Button(this).apply { text = label; textSize = 12f; setOnClickListener { action() } }

    private fun chooseBook() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/epub+zip", "application/pdf", "text/plain", "application/octet-stream"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_OPEN)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        tryOpen(uri, intent.flags)
    }

    @Deprecated("Legacy callback retained for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            tryOpen(uri, data.flags)
        } else if (requestCode == REQUEST_OVERLAY) {
            if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) startFloatingControls()
            else Toast.makeText(this, "未授予悬浮窗权限", Toast.LENGTH_SHORT).show()
        }
    }

    private fun tryOpen(uri: Uri, flags: Int) {
        try {
            val grant = flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            if (grant != 0) try { contentResolver.takePersistableUriPermission(uri, grant) } catch (_: Exception) { }
            closeBook()
            book = BookLoader.load(contentResolver, uri)
            currentUri = uri
            sectionIndex = 0
            textPageIndex = 0
            pdfPage = 0
            restoreProgress()
            rememberBook(uri, (book as? LoadedBook.TextBook)?.title ?: (book as? LoadedBook.PdfBook)?.title ?: "电子书")
            displayCurrent()
        } catch (e: Exception) {
            Toast.makeText(this, "打开失败：" + (e.message ?: "文件无法解析"), Toast.LENGTH_LONG).show()
        }
    }

    private fun turn(delta: Int) {
        when (val current = book) {
            is LoadedBook.TextBook -> {
                val pages = pagesFor(current.sections.getOrElse(sectionIndex) { "" })
                if (delta > 0) {
                    if (textPageIndex < pages.lastIndex) textPageIndex++
                    else if (sectionIndex < current.sections.lastIndex) { sectionIndex++; textPageIndex = 0 }
                } else {
                    if (textPageIndex > 0) textPageIndex--
                    else if (sectionIndex > 0) {
                        sectionIndex--
                        textPageIndex = pagesFor(current.sections[sectionIndex]).lastIndex.coerceAtLeast(0)
                    }
                }
                displayCurrent(animateRipple = true)
                recordRefreshDecision()
            }
            is LoadedBook.PdfBook -> {
                pdfPage = (pdfPage + delta).coerceIn(0, (current.renderer.pageCount - 1).coerceAtLeast(0))
                displayCurrent(animateRipple = true)
                recordRefreshDecision()
            }
            null -> Toast.makeText(this, "请先导入一本书", Toast.LENGTH_SHORT).show()
        }
    }

    private fun recordRefreshDecision() {
        val decision = refreshEngine.onPageTurn()
        refreshEngine.requestSoftwareRedraw(pageView)
        if (decision.recommendFull) {
            val result = refreshEngine.requestHardwareFullRefresh(this, pageView)
            val message = if (result.success) "硬件全刷已执行" else "刷新建议：${decision.reason}。 ${result.message}"
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun showRefreshSettings() {
        RefreshSettingsDialog.show(this, refreshEngine, {
            refreshEngine.requestSoftwareRedraw(pageView)
            pdfView.invalidate()
        }) {
            val result = refreshEngine.requestHardwareFullRefresh(this, pageView)
            if (result.success) "硬件全刷执行成功：${result.message}" else "硬件全刷未执行：${result.message}"
        }
    }

    private fun pagesFor(text: String): List<String> = text.chunked(TEXT_CHARS_PER_PAGE).ifEmpty { listOf("") }

    private fun displayCurrent(animateRipple: Boolean = false) {
        when (val current = book) {
            is LoadedBook.TextBook -> {
                pageView.visibility = View.VISIBLE
                pdfView.visibility = View.GONE
                titleView.text = current.title
                val pages = pagesFor(current.sections.getOrElse(sectionIndex) { "" })
                textPageIndex = textPageIndex.coerceIn(0, pages.lastIndex)
                pageView.showText(pages[textPageIndex], animateRipple)
                statusView.text = "${current.format} · 第 ${sectionIndex + 1}/${current.sections.size} 章"
                pageNumber.text = "${textPageIndex + 1} / ${pages.size} 页"
            }
            is LoadedBook.PdfBook -> {
                pageView.visibility = View.VISIBLE
                pdfView.visibility = View.GONE
                titleView.text = current.title
                if (current.renderer.pageCount > 0) {
                    val page = current.renderer.openPage(pdfPage)
                    val scale = (resources.displayMetrics.widthPixels.toFloat() / page.width).coerceIn(1f, 2.2f)
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    currentBitmap?.recycle()
                    currentBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    currentBitmap?.eraseColor(Color.WHITE)
                    page.render(currentBitmap!!, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageView.showBitmap(currentBitmap!!, animateRipple)
                    page.close()
                }
                statusView.text = "PDF 文档"
                pageNumber.text = "${pdfPage + 1} / ${current.renderer.pageCount} 页"
            }
            null -> Unit
        }
        saveProgress()
    }

    private fun showShelf() {
        val entries = try { JSONArray(prefs.getString("shelf", "[]")) } catch (_: Exception) { JSONArray() }
        if (entries.length() == 0) {
            Toast.makeText(this, "书架还是空的，先导入一本电子书", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = ArrayList<String>()
        val uris = ArrayList<String>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            labels.add(item.optString("title", "未命名书籍"))
            uris.add(item.optString("uri"))
        }
        AlertDialog.Builder(this).setTitle("最近阅读")
            .setItems(labels.toTypedArray()) { _, which ->
                tryOpen(Uri.parse(uris[which]), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.setNegativeButton("关闭", null).show()
    }

    private fun rememberBook(uri: Uri, title: String) {
        val old = try { JSONArray(prefs.getString("shelf", "[]")) } catch (_: Exception) { JSONArray() }
        val result = JSONArray()
        result.put(JSONObject().put("uri", uri.toString()).put("title", title))
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("uri") != uri.toString()) result.put(item)
            if (result.length() >= 30) break
        }
        prefs.edit().putString("shelf", result.toString()).apply()
    }

    private fun progressKey(): String = "progress_" + (currentUri?.toString()?.hashCode() ?: 0)
    private fun saveProgress() {
        if (currentUri == null || book == null) return
        val data = JSONObject().put("section", sectionIndex).put("textPage", textPageIndex).put("pdfPage", pdfPage)
        prefs.edit().putString(progressKey(), data.toString()).apply()
    }
    private fun restoreProgress() {
        val data = try { JSONObject(prefs.getString(progressKey(), "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        sectionIndex = data.optInt("section", 0).coerceAtLeast(0)
        textPageIndex = data.optInt("textPage", 0).coerceAtLeast(0)
        pdfPage = data.optInt("pdfPage", 0).coerceAtLeast(0)
        val text = book as? LoadedBook.TextBook
        if (text != null) {
            sectionIndex = sectionIndex.coerceAtMost((text.sections.size - 1).coerceAtLeast(0))
            textPageIndex = textPageIndex.coerceAtMost((pagesFor(text.sections[sectionIndex]).size - 1).coerceAtLeast(0))
        }
        val pdf = book as? LoadedBook.PdfBook
        if (pdf != null) pdfPage = pdfPage.coerceAtMost((pdf.renderer.pageCount - 1).coerceAtLeast(0))
    }

    private fun bookmarkKey(): String = "bookmarks_" + (currentUri?.toString()?.hashCode() ?: 0)
    private fun showBookmarks() {
        if (book == null) { Toast.makeText(this, "请先打开一本书", Toast.LENGTH_SHORT).show(); return }
        val saved = try { JSONArray(prefs.getString(bookmarkKey(), "[]")) } catch (_: Exception) { JSONArray() }
        val labels = ArrayList<String>()
        for (i in 0 until saved.length()) {
            val item = saved.optJSONObject(i) ?: continue
            labels.add(item.optString("label", "书签 ${i + 1}"))
        }
        val options = arrayOf("添加当前页") + labels.toTypedArray()
        AlertDialog.Builder(this).setTitle("书签").setItems(options) { _, which ->
            if (which == 0) addBookmark() else {
                val item = saved.optJSONObject(which - 1) ?: return@setItems
                sectionIndex = item.optInt("section", 0)
                textPageIndex = item.optInt("textPage", 0)
                pdfPage = item.optInt("pdfPage", 0)
                displayCurrent()
            }
        }.setNegativeButton("关闭", null).show()
    }
    private fun addBookmark() {
        val saved = try { JSONArray(prefs.getString(bookmarkKey(), "[]")) } catch (_: Exception) { JSONArray() }
        val item = JSONObject().put("section", sectionIndex).put("textPage", textPageIndex).put("pdfPage", pdfPage)
            .put("label", "第 ${saved.length() + 1} 个书签 · ${pageNumber.text}")
        saved.put(item)
        prefs.edit().putString(bookmarkKey(), saved.toString()).apply()
        Toast.makeText(this, "已添加书签", Toast.LENGTH_SHORT).show()
    }

    private fun searchBook() {
        val current = book as? LoadedBook.TextBook
        if (current == null) { Toast.makeText(this, "全文搜索目前支持 EPUB 和 TXT", Toast.LENGTH_SHORT).show(); return }
        val input = EditText(this).apply { hint = "输入要查找的文字" }
        AlertDialog.Builder(this).setTitle("书内搜索").setView(input)
            .setPositiveButton("搜索") { _, _ ->
                val query = input.text.toString().trim()
                if (query.isEmpty()) return@setPositiveButton
                val hits = ArrayList<Pair<Int, String>>()
                current.sections.forEachIndexed { index, text ->
                    var from = 0
                    while (from < text.length) {
                        val at = text.indexOf(query, from, ignoreCase = true)
                        if (at < 0) break
                        hits.add(index to text.substring((at - 24).coerceAtLeast(0), (at + query.length + 36).coerceAtMost(text.length)).replace('\n', ' '))
                        from = at + query.length
                        if (hits.size >= 100) break
                    }
                }
                if (hits.isEmpty()) Toast.makeText(this, "没有找到匹配内容", Toast.LENGTH_SHORT).show()
                else AlertDialog.Builder(this).setTitle("找到 ${hits.size} 处（最多显示 100 条）")
                    .setItems(hits.map { "第 ${it.first + 1} 章：${it.second}" }.toTypedArray()) { _, which ->
                        sectionIndex = hits[which].first
                        textPageIndex = (current.sections[sectionIndex].substring(0, current.sections[sectionIndex].indexOf(query, ignoreCase = true).coerceAtLeast(0)).length / TEXT_CHARS_PER_PAGE)
                        displayCurrent()
                    }.setNegativeButton("关闭", null).show()
            }.setNegativeButton("取消", null).show()
    }

    private fun startFloatingControls() {
        try {
            startService(Intent(this, FloatingControlService::class.java))
            Toast.makeText(this, "悬浮翻页控件已开启", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "无法启动悬浮控件", Toast.LENGTH_SHORT).show()
        }
    }

    private fun enableFloatingControls() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), REQUEST_OVERLAY)
        } else startFloatingControls()
    }

    private fun showSettings() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0) }
        val label = TextView(this).apply { text = "字号：${fontSize.toInt()}sp" }
        val seek = SeekBar(this).apply { max = 24; progress = (fontSize - 14).toInt().coerceIn(0, 24) }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, user: Boolean) {
                fontSize = (14 + value).toFloat()
                label.text = "字号：${fontSize.toInt()}sp"
                pageView.setFontSize(fontSize)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) { prefs.edit().putFloat("font_size", fontSize).apply() }
        })
        val theme = Button(this).apply {
            text = if (nightMode) "切换日间模式" else "切换夜间模式"
            setOnClickListener { view ->
                nightMode = !nightMode
                prefs.edit().putBoolean("night_mode", nightMode).apply()
                pageView.setNightMode(nightMode)
                root.setBackgroundColor(if (nightMode) Color.BLACK else 0xFFF7F6F1.toInt())
                titleView.setTextColor(if (nightMode) Color.WHITE else Color.BLACK)
                statusView.setTextColor(if (nightMode) 0xFFBBBBBB.toInt() else 0xFF555555.toInt())
                pageNumber.setTextColor(if (nightMode) Color.WHITE else Color.DKGRAY)
                (view as Button).text = if (nightMode) "切换日间模式" else "切换夜间模式"
            }
        }
        val ripple = Button(this).apply {
            text = if (rippleEnabled) "关闭水波纹动画" else "开启水波纹动画"
            setOnClickListener { view ->
                rippleEnabled = !rippleEnabled
                prefs.edit().putBoolean("ripple_enabled", rippleEnabled).apply()
                pageView.setRippleEnabled(rippleEnabled)
                (view as Button).text = if (rippleEnabled) "关闭水波纹动画" else "开启水波纹动画"
            }
        }
        val eink = Button(this).apply {
            text = if (einkMode) "墨水屏优化：已开启" else "墨水屏优化：已关闭"
            setOnClickListener { view ->
                einkMode = !einkMode
                prefs.edit().putBoolean("eink_mode", einkMode).apply()
                pageView.setEinkMode(einkMode)
                (view as Button).text = if (einkMode) "墨水屏优化：已开启" else "墨水屏优化：已关闭"
                Toast.makeText(this@MainActivity, if (einkMode) "已切换为低帧数、低振幅模式" else "已切换为标准波纹模式", Toast.LENGTH_SHORT).show()
            }
        }
        val overlay = Button(this).apply {
            text = "开启悬浮翻页控件"
            setOnClickListener { enableFloatingControls() }
        }
        val stopOverlay = Button(this).apply {
            text = "关闭悬浮翻页控件"
            setOnClickListener {
                stopService(Intent(this@MainActivity, FloatingControlService::class.java))
                Toast.makeText(this@MainActivity, "悬浮控件已关闭", Toast.LENGTH_SHORT).show()
            }
        }
        val diagnostics = Button(this).apply {
            text = "设备兼容性诊断"
            setOnClickListener { DeviceDiagnostics.show(this@MainActivity, refreshEngine) }
        }
        val accessibility = Button(this).apply {
            text = "打开系统辅助功能设置"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val note = TextView(this).apply {
            text = "核心功能：黑白灰水波纹翻页。墨水屏优化模式采用更少帧数和较低波纹振幅，尽量减少残影；实际刷新效果受设备屏幕与系统策略影响。第三方阅读器无法被普通应用直接替换内部动画，跨应用控制仅能尝试发送系统翻页手势。"
            textSize = 13f
            setPadding(0, 10, 0, 10)
        }
        panel.addView(label); panel.addView(seek); panel.addView(theme); panel.addView(ripple); panel.addView(eink)
        panel.addView(note); panel.addView(overlay); panel.addView(stopOverlay); panel.addView(diagnostics); panel.addView(accessibility)
        AlertDialog.Builder(this).setTitle("阅读设置").setView(panel).setPositiveButton("完成", null).show()
    }

    private fun updateEmptyState() {
        if (book == null) {
            titleView.text = "墨浪 · 水波纹翻页"
            statusView.text = "为 Android 墨水屏设备设计的低闪烁水波纹效果"
            pageView.showText("墨浪 · 水波纹翻页\n\n导入 EPUB、PDF 或 TXT，体验黑白灰水波纹过渡。\n\n默认开启墨水屏优化模式：减少动画帧数与波纹振幅，降低频繁刷新带来的残影。\n\n提示：不同电纸书的屏幕刷新策略各不相同，动画观感以实际设备为准。")
            pageNumber.text = "等待打开书籍"
        }
    }

    private fun closeBook() {
        saveProgress()
        currentBitmap?.recycle()
        currentBitmap = null
        (book as? LoadedBook.PdfBook)?.let { try { it.renderer.close() } catch (_: Exception) {}; try { it.descriptor.close() } catch (_: Exception) {} }
        book = null
    }

    override fun onDestroy() {
        closeBook()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN = 701
        private const val REQUEST_OVERLAY = 703
        private const val TEXT_CHARS_PER_PAGE = 420
    }
}
