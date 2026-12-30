package com.aftd.moink

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

sealed class LoadedBook {
    data class TextBook(val title: String, val sections: List<String>, val format: String) : LoadedBook()
    data class PdfBook(val title: String, val renderer: PdfRenderer, val descriptor: ParcelFileDescriptor) : LoadedBook()
}

object BookLoader {
    fun load(resolver: ContentResolver, uri: Uri): LoadedBook {
        val name = queryName(resolver, uri) ?: "未命名书籍"
        return when (name.substringAfterLast('.', "").lowercase()) {
            "txt" -> LoadedBook.TextBook(name, listOf(readText(resolver, uri)), "TXT")
            "epub" -> loadEpub(resolver, uri, name)
            "pdf" -> {
                val fd = resolver.openFileDescriptor(uri, "r") ?: error("无法打开 PDF 文件")
                try { LoadedBook.PdfBook(name, PdfRenderer(fd), fd) }
                catch (e: Exception) { fd.close(); throw e }
            }
            else -> error("暂不支持此格式。当前优先支持 EPUB、PDF、TXT。")
        }
    }

    private fun queryName(resolver: ContentResolver, uri: Uri): String? {
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun readText(resolver: ContentResolver, uri: Uri): String {
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("无法读取文本文件")
        for (charsetName in listOf("UTF-8", "UTF-16", "GB18030")) {
            try {
                val decoder = Charset.forName(charsetName).newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                return decoder.decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
            } catch (_: Exception) { }
        }
        return String(bytes, Charset.forName("GB18030"))
    }

    private fun loadEpub(resolver: ContentResolver, uri: Uri, fallbackTitle: String): LoadedBook.TextBook {
        val entries = HashMap<String, ByteArray>()
        resolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val out = ByteArrayOutputStream()
                        zip.copyTo(out)
                        entries[entry.name.replace('\\', '/')] = out.toByteArray()
                    }
                    zip.closeEntry()
                }
            }
        } ?: error("无法读取 EPUB 文件")

        val containerBytes = entries["META-INF/container.xml"] ?: error("EPUB 缺少 container.xml")
        val container = Jsoup.parse(String(containerBytes, Charsets.UTF_8), "", Parser.xmlParser())
        val opfPath = container.selectFirst("rootfile")?.attr("full-path")?.takeIf { it.isNotBlank() }
            ?: error("EPUB 缺少 OPF 书籍目录")
        val opfBytes = entries[opfPath] ?: error("找不到 EPUB 目录文件：" + opfPath)
        val opf = Jsoup.parse(String(opfBytes, Charsets.UTF_8), "", Parser.xmlParser())
        val title = opf.selectFirst("metadata title")?.text()?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val base = opfPath.substringBeforeLast('/', "")
        val manifest = opf.select("manifest item").associate { it.attr("id") to it.attr("href") }
        val sections = opf.select("spine itemref").mapNotNull { item ->
            val href = manifest[item.attr("idref")] ?: return@mapNotNull null
            val path = normalizePath(if (base.isEmpty()) href else base + "/" + href)
            val bytes = entries[path] ?: return@mapNotNull null
            val html = Jsoup.parse(String(bytes, Charsets.UTF_8))
            html.select("script,style,svg,nav").remove()
            html.body().text().trim().takeIf { it.isNotEmpty() }
        }
        if (sections.isEmpty()) error("没有找到 EPUB 正文内容")
        return LoadedBook.TextBook(title, sections, "EPUB")
    }

    private fun normalizePath(path: String): String {
        val stack = ArrayDeque<String>()
        path.split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }
}
