package com.lume.reader.format

import androidx.compose.ui.text.AnnotatedString
import com.lume.reader.data.TocItem

/**
 * 纯文本 -> 结构化块。识别空行分段，并尽量识别「第 N 章 / Chapter N」一类章节标题。
 * 超长段落会按句读切分，避免单块过大拖慢排版。
 */
object TxtParser {

    private const val MAX_BLOCK_CHARS = 900

    private val chapterRegex = Regex(
        """^\s*(?:第\s*[0-9０-９一二三四五六七八九十百千万零〇两]+\s*[章节節回卷部篇集]|Chapter\s+[0-9IVXLC]+|CHAPTER\s+[0-9IVXLC]+|序章|序言|楔子|引子|尾声|后记|番外)"""
    )
    private val volumeRegex = Regex("""^\s*(?:第\s*[0-9０-９一二三四五六七八九十百千万零〇两]+\s*[卷部])""")
    private val sentenceEnd = charArrayOf('。', '！', '？', '；', '.', '!', '?', ';', '”', '」')

    fun parse(text: String): RichDoc {
        // 没有 \r 时避免整份文本再复制一次
        val normalized = if (text.indexOf('\r') < 0) text else text.replace("\r\n", "\n").replace('\r', '\n')
        val blocks = mutableListOf<Block>()
        val toc = mutableListOf<TocItem>()
        val paragraph = StringBuilder()
        var title: String? = null
        var chapterSeq = 0

        fun flush() {
            if (paragraph.isEmpty()) return
            val body = paragraph.toString().trim()
            paragraph.setLength(0)
            if (body.isEmpty()) return
            splitLong(body).forEachIndexed { index, piece ->
                // 只有第一片带首行缩进，后续切片视为同段续文
                blocks += Block(
                    BlockKind.PARAGRAPH,
                    AnnotatedString(piece),
                    level = if (index == 0) 0 else 1,
                )
            }
        }

        normalized.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> flush()
                isChapterHeading(trimmed) -> {
                    flush()
                    chapterSeq++
                    val id = "c$chapterSeq"
                    val isVolume = volumeRegex.containsMatchIn(trimmed)
                    blocks += Block(
                        BlockKind.HEADING,
                        AnnotatedString(trimmed),
                        level = if (isVolume) 1 else 2,
                        anchor = id,
                    )
                    toc += TocItem(
                        title = trimmed,
                        level = if (isVolume) 1 else 2,
                        anchor = id,
                        chapterIndex = chapterSeq - 1,
                    )
                    if (title == null) title = trimmed
                }
                else -> {
                    if (paragraph.isNotEmpty()) {
                        val last = paragraph.last()
                        val first = trimmed.first()
                        if (last.isLetterOrDigit() && first.isLetterOrDigit()) paragraph.append(' ')
                    }
                    paragraph.append(trimmed)
                }
            }
        }
        flush()

        return RichDoc(
            blocks = blocks,
            toc = toc,
            title = title,
        )
    }

    private fun splitLong(text: String): List<String> {
        if (text.length <= MAX_BLOCK_CHARS) return listOf(text)
        val out = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = (start + MAX_BLOCK_CHARS).coerceAtMost(text.length)
            if (end < text.length) {
                val floor = start + MAX_BLOCK_CHARS / 2
                var cut = -1
                for (i in end - 1 downTo floor) {
                    if (text[i] in sentenceEnd) {
                        cut = i + 1
                        break
                    }
                }
                if (cut > start) end = cut
            }
            out += text.substring(start, end).trim()
            start = end
        }
        return out.filter { it.isNotEmpty() }
    }

    private fun isChapterHeading(line: String): Boolean {
        if (line.length > 46) return false
        if (line.endsWith("。") || line.endsWith("，") || line.endsWith("：")) return false
        return chapterRegex.containsMatchIn(line)
    }

    /** 供导入期摘要复用：判断一行是否像章节标题。 */
    fun looksLikeChapter(line: String): Boolean = isChapterHeading(line)

    /**
     * 导入期摘要：单遍扫描行，只统计标题、章节数与字数，
     * 不构建任何 Block / AnnotatedString，几十 MB 的文本也能秒级完成。
     */
    fun summarize(text: String): TextSummary {
        var chapters = 0
        var title: String? = null
        var start = 0
        val n = text.length
        while (start <= n) {
            var end = text.indexOf('\n', start)
            if (end < 0) end = n
            var s = start
            var e = end
            while (s < e && text[s].isWhitespace()) s++
            while (e > s && text[e - 1].isWhitespace()) e--
            if (e > s && e - s <= 46) {
                val line = text.substring(s, e)
                if (isChapterHeading(line)) {
                    chapters++
                    if (title == null) title = line
                }
            }
            if (end >= n) break
            start = end + 1
        }
        return TextSummary(title, chapters, TextRead.wordCount(text))
    }

    fun escape(s: String): String = s
}
