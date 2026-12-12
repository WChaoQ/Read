package com.lume.reader.format

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import com.lume.reader.data.BookFormat
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader

/**
 * 导入时快速提取元信息：标题、作者、章节数、封面、字数。
 * 直接在源文件（SAF 描述符 / 字节流）上探测，不落盘；
 * 文本类文件流式扫描，不再把整份文件读进内存。
 */
object BookProbe {

    data class Info(
        val title: String?,
        val author: String?,
        val chapters: Int,
        val cover: ByteArray?,
        val words: Int,
    )

    /** stream：文本类内容（流式读取）；pfd：EPUB / PDF 需要随机访问时打开。 */
    fun probe(
        format: BookFormat,
        fallbackName: String,
        stream: () -> InputStream?,
        pfd: () -> ParcelFileDescriptor?,
    ): Info = runCatching {
        when (format) {
            // 文本类只做单遍摘要（标题 / 章节数 / 字数），不再全文解析成排版块
            BookFormat.MD -> streamText(fallbackName, stream(), isMd = true)
            BookFormat.TXT -> streamText(fallbackName, stream(), isMd = false)
            BookFormat.EPUB -> {
                val descriptor = pfd() ?: error("无法打开文件")
                EpubBook.open(descriptor).use { epub ->
                    Info(epub.title ?: fallbackName, epub.author, epub.chapters.size, epub.coverBytes, 0)
                }
            }
            BookFormat.PDF -> {
                val descriptor = pfd() ?: error("无法打开文件")
                PdfBook.open(descriptor).use { pdf ->
                    val cover = pdf.render(0, 480)?.let { bmp ->
                        ByteArrayOutputStream().use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                            bmp.recycle()
                            out.toByteArray()
                        }
                    }
                    Info(fallbackName, null, pdf.pageCount, cover, 0)
                }
            }
        }
    }.getOrElse {
        Info(fallbackName, null, 0, null, 0)
    }

    /**
     * 流式文本摘要：先读 8KB 判断编码，再逐行寻找书名。
     * 书库只用得到标题（章节数 / 字数并未展示），因此命中首个标题即停止读取，
     * 大文本导入不再为统计遍历全文，CPU 与耗时都显著下降。
     */
    private fun streamText(fallbackName: String, input: InputStream?, isMd: Boolean): Info {
        if (input == null) return Info(fallbackName, null, 0, null, 0)
        var title: String? = null
        input.use { ins ->
            val head = readUpTo(ins, 8 * 1024)
            val (charset, skip) = TextRead.charsetOf(head)
            val prefix = ByteArrayInputStream(if (skip > 0) head.copyOfRange(skip, head.size) else head)
            BufferedReader(InputStreamReader(java.io.SequenceInputStream(prefix, ins), charset)).use { reader ->
                var scanned = 0
                // 最多找 4000 行：正常书籍的书名都在很靠前的位置，
                // 过长仍找不到就用文件名兜底，不必为极端文件读完整本。
                while (scanned < 4000) {
                    val raw = reader.readLine() ?: break
                    scanned++
                    val line = raw.trim()
                    if (line.isEmpty()) continue
                    val found = if (isMd) markdownTitle(line) else plainTitle(line)
                    if (found != null) {
                        title = found
                        break
                    }
                }
            }
        }
        return Info(title ?: fallbackName, null, 0, null, 0)
    }

    /** Markdown：一级 / 二级标题。 */
    private fun markdownTitle(line: String): String? {
        if (line[0] != '#') return null
        var level = 0
        while (level < line.length && line[level] == '#') level++
        if (level !in 1..2) return null
        return line.substring(level).trim().takeIf { it.isNotEmpty() }
    }

    /** 纯文本：形如「第 N 章 / Chapter N」的短行。 */
    private fun plainTitle(line: String): String? {
        if (line.length > 46) return null
        return if (TxtParser.looksLikeChapter(line)) line else null
    }

    private fun readUpTo(input: InputStream, max: Int): ByteArray {
        val buffer = ByteArray(max)
        var read = 0
        while (read < max) {
            val n = input.read(buffer, read, max - read)
            if (n <= 0) break
            read += n
        }
        return if (read == max) buffer else buffer.copyOf(read)
    }

    fun guessTitle(rawName: String): String {
        val trimmed = rawName.substringBeforeLast('.', rawName).ifBlank { rawName }
        return trimmed.replace('_', ' ').trim().ifBlank { rawName }
    }

    /**
     * 识别文件格式：扩展名 -> MIME -> 文件头（magic）-> 文本特征。
     * 不因为文件名奇怪就拒绝导入，尽量按内容判断。
     */
    fun detect(name: String, mime: String?, head: () -> ByteArray?): BookFormat? {
        BookFormat.of(name)?.let { return it }
        when (mime) {
            "application/pdf" -> return BookFormat.PDF
            "application/epub+zip" -> return BookFormat.EPUB
            "text/markdown", "text/x-markdown" -> return BookFormat.MD
            "text/plain" -> return BookFormat.TXT
        }
        val bytes = head() ?: return null
        if (bytes.size >= 5 && startsWithAscii(bytes, "%PDF")) return BookFormat.PDF
        if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            val probe = String(bytes, 0, minOf(bytes.size, 8192), Charsets.ISO_8859_1)
            return if (probe.contains("application/epub+zip") || probe.contains("META-INF/container.xml")) {
                BookFormat.EPUB
            } else {
                null // 其他 zip（docx、apk 等）不当成电子书
            }
        }
        return if (looksLikeText(bytes)) BookFormat.TXT else null
    }

    private fun startsWithAscii(bytes: ByteArray, prefix: String): Boolean {
        if (bytes.size < prefix.length) return false
        for (i in prefix.indices) if (bytes[i] != prefix[i].code.toByte()) return false
        return true
    }

    private fun looksLikeText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val n = minOf(bytes.size, 8192)
        var control = 0
        for (i in 0 until n) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F)) control++
        }
        return control * 100 / n < 5
    }
}
