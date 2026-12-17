package com.wchaoq.reader.format

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * EPUB 容器内 XHTML / XML 的字符集解码。
 * 仅服务于 EPUB 资源，不提供独立 TXT 文件读取功能。
 */
internal object EpubTextDecoder {
    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            // Fall back to GB18030 for legacy EPUB XHTML.
        }
        val gb = runCatching { String(bytes, Charset.forName("GB18030")) }.getOrNull()
        return if (gb != null && !gb.contains('\uFFFD')) gb else String(bytes, Charsets.ISO_8859_1)
    }

    /** Detect BOM or the likely encoding from a prefix; the tail may end mid-codepoint. */
    fun charsetOf(head: ByteArray): Pair<Charset, Int> {
        if (head.size >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte()) {
            return Charsets.UTF_8 to 3
        }
        if (head.size >= 2 && head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte()) return Charsets.UTF_16LE to 2
        if (head.size >= 2 && head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte()) return Charsets.UTF_16BE to 2
        val trimmed = if (head.size > 3) head.copyOfRange(0, head.size - 3) else head
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(trimmed))
            return Charsets.UTF_8 to 0
        } catch (_: CharacterCodingException) {
            return Charset.forName("GB18030") to 0
        }
    }
}
