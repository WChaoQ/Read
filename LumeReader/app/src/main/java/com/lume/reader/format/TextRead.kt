package com.lume.reader.format

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** 导入期的轻量摘要：只统计标题 / 章节数 / 字数，不构建排版块。 */
data class TextSummary(val title: String?, val chapters: Int, val words: Int)

/**
 * 文本读取与编码嗅探。
 * 顺序：BOM -> 严格 UTF-8 校验 -> GB18030（覆盖 GBK/GB2312）-> Latin-1 兜底。
 */
object TextRead {
    private const val MAX_BYTES = 32L * 1024 * 1024

    fun read(file: File): String {
        val length = minOf(file.length(), MAX_BYTES).toInt()
        val bytes = ByteArray(length)
        file.inputStream().use { input ->
            var read = 0
            while (read < length) {
                val n = input.read(bytes, read, length - read)
                if (n <= 0) break
                read += n
            }
        }
        return decode(bytes)
    }

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // BOM
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        // 严格 UTF-8
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            // 继续尝试中文编码
        }
        val gb = runCatching { String(bytes, Charset.forName("GB18030")) }.getOrNull()
        if (gb != null && !gb.contains('\uFFFD')) return gb
        return String(bytes, Charsets.ISO_8859_1)
    }

    /** 粗略统计字数（中英文混排）。 */
    fun wordCount(text: String): Int {
        var count = 0
        var inWord = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                inWord = false
            } else if (ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF) {
                count++
                inWord = false
            } else if (ch.isLetterOrDigit()) {
                if (!inWord) count++
                inWord = true
            } else {
                inWord = false
            }
        }
        return count
    }

    /**
     * 根据文件头推断字符集与需跳过的 BOM 字节数，供流式读取使用。
     * 头部末尾可能截断多字节字符，校验时去掉最后 3 字节再验。
     */
    fun charsetOf(head: ByteArray): Pair<Charset, Int> {
        if (head.size >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte()) {
            return Charsets.UTF_8 to 3
        }
        if (head.size >= 2 && head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte()) {
            return Charsets.UTF_16LE to 2
        }
        if (head.size >= 2 && head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte()) {
            return Charsets.UTF_16BE to 2
        }
        val trimmed = if (head.size > 3) head.copyOfRange(0, head.size - 3) else head
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(trimmed))
            return Charsets.UTF_8 to 0
        } catch (_: CharacterCodingException) {
            // 不是合法 UTF-8，按中文编码兜底
        }
        return Charset.forName("GB18030") to 0
    }
}
