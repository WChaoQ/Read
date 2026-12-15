package com.lume.reader.format

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import com.lume.reader.data.BookFormat
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** EPUB 导入探测：仅接受 EPUB 容器，不再嗅探或解析其他文档格式。 */
object BookProbe {

    data class Info(
        val title: String?,
        val author: String?,
        val chapters: Int,
        val cover: ByteArray?,
    )

    fun probe(
        fallbackName: String,
        pfd: () -> ParcelFileDescriptor?,
    ): Info = runCatching {
        val descriptor = pfd() ?: error("无法打开 EPUB 文件")
        EpubBook.open(descriptor).use { epub ->
            Info(epub.title ?: fallbackName, epub.author, epub.chapters.size, epub.coverBytes)
        }
    }.getOrElse {
        Info(fallbackName, null, 0, null)
    }

    fun detect(name: String, mime: String?, head: () -> ByteArray?): BookFormat? {
        if (name.substringAfterLast('.', "").equals("epub", ignoreCase = true)) return BookFormat.EPUB
        if (mime == "application/epub+zip") return BookFormat.EPUB
        val bytes = head() ?: return null
        if (bytes.size < 4 || bytes[0] != 0x50.toByte() || bytes[1] != 0x4B.toByte()) return null
        val probe = String(bytes, 0, minOf(bytes.size, 16 * 1024), Charsets.ISO_8859_1)
        return BookFormat.EPUB.takeIf {
            probe.contains("META-INF/container.xml") || probe.contains("application/epub+zip")
        }
    }

    fun guessTitle(rawName: String): String {
        val trimmed = rawName.substringBeforeLast('.', rawName).ifBlank { rawName }
        return trimmed.replace('_', ' ').trim().ifBlank { rawName }
    }
}
