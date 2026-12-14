package com.lume.reader.format

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.lume.reader.data.TocItem

/**
 * 自研 Markdown 解析器（不依赖任何第三方库）。
 * 支持：标题、段落、引用、围栏/缩进代码、有序/无序列表（含嵌套与任务列表）、
 * 表格、分隔线；行内：粗体、斜体、删除线、行内代码、链接、图片(取 alt)。
 */
object MarkdownParser {

    // 预编译：这些正则原先在每行判定中临时构造，大文件下开销显著
    private val bulletItemRe = Regex("^[-*+]\\s+(.*)$")
    private val orderedItemRe = Regex("^(\\d{1,3})[.)]\\s+(.*)$")
    private val bulletStartRe = Regex("""^[-*+]\s+""")
    private val orderedStartRe = Regex("""^\d{1,3}[.)]\s+""")
    private val taskOnlyRe = Regex("""^[-*+]\s*\[[ xX]]\s*$""")
    private val tableSepRe = Regex("""^\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?$""")
    private val escapeRe = Regex("""\\([\\`*_{}\[\]()#+\-.!~>|])""")

    /** 单段最大字符数：超过即按句读切块，避免巨型 AnnotatedString 拖慢排版。 */
    private const val MAX_PARAGRAPH_CHARS = 1200
    private val punctuation = charArrayOf('。', '！', '？', '；', '…', '.', '!', '?', ';', '”', '」', '\n')

    fun parse(source: String): RichDoc {
        val normalized = if (source.indexOf('\r') < 0) source else source.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        val collector = Collector()
        collector.parseBlocks(lines)
        val title = collector.toc.firstOrNull { it.level == 1 }?.title
            ?: collector.toc.firstOrNull()?.title
        return RichDoc(
            blocks = collector.blocks,
            toc = collector.toc.filter { it.level <= 3 },
            title = title,
            rawMarkdown = normalized,
        )
    }

    /**
     * 导入期摘要：只扫描标题行，构建 Block，速度快、内存低。
     */
    fun summarize(source: String): TextSummary {
        var chapters = 0
        var title: String? = null
        for (raw in source.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line[0] != '#') continue
            var level = 0
            while (level < line.length && line[level] == '#') level++
            if (level !in 1..2) continue
            val label = line.substring(level).trim()
            if (label.isEmpty()) continue
            chapters++
            if (title == null) title = label
        }
        return TextSummary(title, chapters, TextRead.wordCount(source))
    }

    private class Collector {
        val blocks = mutableListOf<Block>()
        val toc = mutableListOf<TocItem>()
        private var seq = 0

        /** 解析一组行，返回消费的行数。 */
        fun parseBlocks(lines: List<String>): Int {
            var i = 0
            while (i < lines.size) {
                val raw = lines[i]
                val line = raw.trimStart()
                val indent = raw.length - line.length

                when {
                    line.isBlank() -> i++

                    isFence(line) -> {
                        val fenceChar = line[0]
                        val lang = line.trimStart(fenceChar).trim().substringBefore(' ').takeIf { it.isNotBlank() }
                        val body = StringBuilder()
                        i++
                        while (i < lines.size && !lines[i].trimStart().startsWith("$fenceChar$fenceChar$fenceChar")) {
                            body.appendLine(lines[i])
                            i++
                        }
                        i++ // 跳过闭合围栏
                        addCode(body.toString().trimEnd(), lang)
                    }

                    indent >= 4 && line.isNotBlank() -> {
                        val body = StringBuilder()
                        while (i < lines.size) {
                            val r = lines[i]
                            val l = r.trimStart()
                            if (r.length - l.length >= 4 && l.isNotBlank()) {
                                body.appendLine(l)
                                i++
                            } else if (l.isBlank()) {
                                // 空行：看后面是否仍是缩进代码
                                var j = i + 1
                                while (j < lines.size && lines[j].isBlank()) j++
                                if (j < lines.size && lines[j].length - lines[j].trimStart().length >= 4) {
                                    body.appendLine()
                                    i++
                                } else break
                            } else break
                        }
                        addCode(body.toString().trimEnd(), null)
                    }

                    line.isNotBlank() && i + 1 < lines.size && isSetextHeading(lines[i + 1]) -> {
                        val level = if (lines[i + 1].trimStart().startsWith("=")) 1 else 2
                        val id = "h${++seq}"
                        blocks += Block(
                            BlockKind.HEADING,
                            inline(line.trim(), if (level == 1) FontWeight.SemiBold else FontWeight.Medium),
                            level = level,
                            anchor = id,
                        )
                        toc += TocItem(title = line.trim(), level = level, anchor = id)
                        i += 2
                    }

                    line.startsWith("$") -> {
                        val body = StringBuilder()
                        i++
                        while (i < lines.size && !lines[i].trimStart().startsWith("$")) {
                            body.appendLine(lines[i])
                            i++
                        }
                        if (i < lines.size) i++
                        addCode(body.toString().trimEnd(), "math")
                    }

                    line.startsWith("#") && line.takeWhile { it == '#' }.length in 1..6 ->
                        {
                            val level = line.takeWhile { it == '#' }.length
                            val text = line.drop(level).trim().trimEnd('#').trim()
                            if (text.isNotEmpty()) {
                                val id = "h${++seq}"
                                blocks += Block(
                                    BlockKind.HEADING,
                                    inline(text, if (level <= 2) FontWeight.SemiBold else FontWeight.Medium),
                                    level = level,
                                    anchor = id,
                                )
                                toc += TocItem(title = text, level = level, anchor = id)
                            }
                            i++
                        }

                    line.startsWith(">") -> {
                        val quoted = StringBuilder()
                        while (i < lines.size) {
                            val l = lines[i].trimStart()
                            if (l.startsWith(">")) {
                                quoted.appendLine(l.removePrefix(">").removePrefix(" "))
                                i++
                            } else if (l.isNotBlank() && quoted.isNotEmpty()) {
                                quoted.appendLine(l) // 懒续行
                                i++
                            } else break
                        }
                        val inner = quoted.toString().split('\n')
                        var consumed = 0
                        val before = blocks.size
                        val innerCollector = Collector()
                        consumed = innerCollector.parseBlocks(inner)
                        for (b in innerCollector.blocks) {
                            blocks += if (b.kind == BlockKind.PARAGRAPH || b.kind == BlockKind.LIST) {
                                b.copy(kind = BlockKind.QUOTE, level = 0, marker = b.marker)
                            } else b
                        }
                    }

                    line.isNotBlank() && image.matchEntire(line.trim()) != null -> {
                        val match = image.matchEntire(line.trim())!!
                        blocks += Block(
                            BlockKind.IMAGE,
                            AnnotatedString(match.groupValues[1]),
                            imagePath = match.groupValues[2],
                        )
                        i++
                    }

                    isHr(line) -> {
                        blocks += Block(BlockKind.RULE)
                        i++
                    }

                    isTableStart(lines, i) -> {
                        val header = splitRow(line)
                        i += 2 // 表头 + 分隔行
                        val rows = mutableListOf(header)
                        while (i < lines.size) {
                            val l = lines[i].trim()
                            if (l.isBlank() || !l.contains('|')) break
                            rows += splitRow(l)
                            i++
                        }
                        val width = rows.maxOfOrNull { it.size } ?: 0
                        blocks += Block(
                            BlockKind.TABLE,
                            rows = rows.map { r -> List(width) { idx -> r.getOrElse(idx) { "" } } },
                        )
                    }

                    isListItem(line) -> i += parseList(lines, i, raw.length - line.length)

                    else -> {
                        val para = StringBuilder()
                        while (i < lines.size) {
                            val l = lines[i].trim()
                            if (l.isBlank() || isBlockStart(l)) break
                            para.append(if (para.isEmpty()) l else "\n$l")
                            i++
                        }
                        val text = para.toString()
                        if (text.isNotBlank() && text != "\\") {
                            // 超长段落按句读切开：单个块过大时测量、分页与滚动都会明显变慢
                            splitLongParagraph(text).forEachIndexed { index, piece ->
                                blocks += Block(
                                    BlockKind.PARAGRAPH,
                                    inline(piece),
                                    level = if (index == 0) 0 else 1,
                                )
                            }
                        }
                    }
                }
            }
            return i
        }

        private fun addCode(body: String, lang: String?) {
            if (body.isBlank()) return
            blocks += Block(
                BlockKind.CODE,
                AnnotatedString(body),
                codeLang = lang,
            )
        }

        /** 解析列表（含嵌套），返回消费的行数。 */
        private fun parseList(lines: List<String>, start: Int, baseIndent: Int): Int {
            var i = start
            var ordered = false
            var number = 1
            var index = 0

            fun markerInfo(raw: String): Pair<String, String>? {
                val trimmed = raw.trimStart()
                val lead = raw.length - trimmed.length
                if (lead < baseIndent || lead > baseIndent + 4) return null
                bulletItemRe.find(trimmed)?.let {
                    val content = it.groupValues[1]
                    if (content.isBlank()) return null
                    return "•" to content
                }
                orderedItemRe.find(trimmed)?.let {
                    return "${it.groupValues[1]}." to it.groupValues[2]
                }
                return null
            }

            val first = markerInfo(lines.getOrNull(i) ?: return 0) ?: return 0
            ordered = first.first != "•"
            if (ordered) number = first.first.dropLast(1).toIntOrNull() ?: 1

            while (i < lines.size) {
                val raw = lines[i]
                val trimmed = raw.trimStart()
                val lead = raw.length - trimmed.length

                if (trimmed.isBlank()) {
                    var j = i + 1
                    while (j < lines.size && lines[j].isBlank()) j++
                    val next = lines.getOrNull(j)
                    val nextLead = next?.let { it.length - it.trimStart().length } ?: -1
                    if (next != null && ((nextLead in baseIndent..baseIndent + 4 && markerInfo(next) != null) || nextLead > baseIndent)) {
                        i++
                        continue
                    }
                    break
                }

                if (lead < baseIndent) break

                val marker = markerInfo(raw)
                if (marker == null && lead > baseIndent) {
                    // 本项的续行内容
                    i++
                    continue
                }
                if (marker == null) break
                if (lead > baseIndent) {
                    // 更深层嵌套列表：递归解析为子列表
                    i += parseList(lines, i, lead)
                    continue
                }

                // 收集本项内容
                val content = StringBuilder(marker.second)
                i++
                while (i < lines.size) {
                    val r = lines[i]
                    val t = r.trimStart()
                    val l2 = r.length - t.length
                    when {
                        t.isBlank() -> {
                            var j = i + 1
                            while (j < lines.size && lines[j].isBlank()) j++
                            val nl = lines.getOrNull(j)
                            val nlLead = nl?.let { it.length - it.trimStart().length } ?: -1
                            if (nl != null && nlLead > baseIndent) {
                                content.append(' ')
                                i++
                            } else break
                        }
                        l2 > baseIndent -> {
                            content.append(' ').append(t)
                            i++
                        }
                        else -> break
                    }
                }

                var text = content.toString().trim()
                var taskPrefix: String? = null
                if (text.startsWith("[ ] ") || text == "[ ]") {
                    taskPrefix = "☐"
                    text = text.removePrefix("[ ]").trim()
                } else if (text.startsWith("[x] ") || text.startsWith("[X] ") || text == "[x]" || text == "[X]") {
                    taskPrefix = "☑"
                    text = text.drop(3).trim()
                }

                if (text.isNotBlank()) {
                    blocks += Block(
                        BlockKind.LIST,
                        inline(text),
                        level = baseIndent / 2,
                        marker = taskPrefix ?: (if (ordered) "${number + index}." else "•"),
                    )
                }
                index++
            }
            return i - start
        }
    }

    // ---------------------------------------------------------------- 行内解析

    private val escape = Regex("""\\([\\`*_{}\[\]()#+\-.!~>|])""")
    private val codeSpan = Regex("""^`+([^`]+)`+""")
    private val image = Regex("""^!\[([^\]]*)]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
    private val link = Regex("""^\[([^\]]+)]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
    private val strongStar = Regex("""^\*\*(.+?)\*\*""")
    private val strongUnderscore = Regex("""^__(.+?)__""")
    private val strike = Regex("""^~~(.+?)~~""")
    private val emStar = Regex("""^\*(.+?)\*""")
    private val emUnderscore = Regex("""^_(.+?)_""")
    private val autolink = Regex("""^<(https?://[^>]+)>""")

    private fun inline(src: String, baseWeight: FontWeight? = null): AnnotatedString =
        buildAnnotatedString {
            if (baseWeight != null) pushStyle(SpanStyle(fontWeight = baseWeight))
            appendInline(src)
            if (baseWeight != null) pop()
        }

    private fun AnnotatedString.Builder.appendInline(src0: String) {
        var rest = src0
        while (rest.isNotEmpty()) {
            // 先做转义与普通文本扫描：找到下一个行内标记起点
            val next = findMarker(rest)
            if (next == null) {
                append(unescape(rest))
                return
            }
            if (next > 0) append(unescape(rest.substring(0, next)))
            rest = rest.substring(next)

            val handled = when {
                rest.startsWith("\\") -> {
                    escape.matchAt(rest, 0)?.let { m ->
                        append(m.groupValues[1])
                        m.value.length
                    }
                }
                rest.startsWith("`") -> {
                    codeSpan.matchAt(rest, 0)?.let { m ->
                        pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
                        append(m.groupValues[1])
                        pop()
                        m.value.length
                    }
                }
                rest.startsWith("![") -> {
                    image.matchAt(rest, 0)?.let { m ->
                        val alt = m.groupValues[1]
                        if (alt.isNotBlank()) append(alt)
                        m.value.length
                    }
                }
                rest.startsWith("[") -> {
                    link.matchAt(rest, 0)?.let { m ->
                        val start = length
                        appendInline(m.groupValues[1])
                        if (length > start) {
                            addStringAnnotation("url", m.groupValues[2], start, length)
                        }
                        m.value.length
                    }
                }
                rest.startsWith("<") -> {
                    autolink.matchAt(rest, 0)?.let { m ->
                        val start = length
                        append(m.groupValues[1])
                        addStringAnnotation("url", m.groupValues[1], start, length)
                        m.value.length
                    }
                }
                rest.startsWith("~~") -> {
                    strike.matchAt(rest, 0)?.let { m ->
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        appendInline(m.groupValues[1])
                        pop()
                        m.value.length
                    }
                }
                rest.startsWith("**") -> {
                    strongStar.matchAt(rest, 0)?.let { m ->
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                        appendInline(m.groupValues[1])
                        pop()
                        m.value.length
                    }
                }
                rest.startsWith("__") -> {
                    strongUnderscore.matchAt(rest, 0)?.let { m ->
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                        appendInline(m.groupValues[1])
                        pop()
                        m.value.length
                    }
                }
                rest.startsWith("*") -> {
                    emStar.matchAt(rest, 0)?.let { m ->
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        appendInline(m.groupValues[1])
                        pop()
                        m.value.length
                    }
                }
                rest.startsWith("_") -> {
                    emUnderscore.matchAt(rest, 0)?.let { m ->
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        appendInline(m.groupValues[1])
                        pop()
                        m.value.length
                    }
                }
                else -> null
            }
            if (handled == null) {
                // 标记无法闭合，按普通文本输出一个字符
                append(rest[0].toString())
                rest = rest.substring(1)
            } else {
                rest = rest.substring(handled)
            }
        }
    }

    private fun unescape(t: String): String {
        // 绝大多数正文没有反斜杠转义：先扫一遍字符，没有 '\' 就直接返回原串，
        // 省掉为每段普通文字构造 Matcher 的开销
        if (t.indexOf('\\') < 0) return t
        return t.replace(escapeRe, "$1")
    }

    /** 超长段落按句读切分，避免单个块过大拖慢测量、分页与滚动。 */
    private fun splitLongParagraph(text: String): List<String> {
        if (text.length <= MAX_PARAGRAPH_CHARS) return listOf(text)
        val out = ArrayList<String>(text.length / MAX_PARAGRAPH_CHARS + 1)
        var start = 0
        while (start < text.length) {
            var end = (start + MAX_PARAGRAPH_CHARS).coerceAtMost(text.length)
            if (end < text.length) {
                val floor = start + MAX_PARAGRAPH_CHARS / 2
                for (k in end - 1 downTo floor) {
                    if (text[k] in punctuation) {
                        end = k + 1
                        break
                    }
                }
            }
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) out += piece
            start = end
        }
        return if (out.isEmpty()) listOf(text) else out
    }

    private fun findMarker(s: String): Int? {
        for (i in s.indices) {
            when (s[i]) {
                '\\', '`', '*', '_', '[', '!', '<', '~' -> {
                    // '~' 只有 ~~ 才算
                    if (s[i] == '~' && (i + 1 >= s.length || s[i + 1] != '~')) continue
                    return i
                }
            }
        }
        return null
    }

    // ---------------------------------------------------------------- 块判定

    /** 该行是否为块级元素起点（用于结束段落聚合）。 */
    private fun isBlockStart(line: String): Boolean =
        isFence(line) || line.startsWith("#") || line.startsWith(">") || isHr(line) ||
            isListItem(line) || line.trim().takeWhile { it == '#' }.length in 1..6

    private fun isSetextHeading(line: String): Boolean = line.trim().let { it.isNotEmpty() && (it.all { c -> c == '=' } || it.all { c -> c == '-' }) }

    private fun isFence(line: String): Boolean {
        val t = line.trimStart()
        return t.startsWith("```") || t.startsWith("~~~")
    }

    private fun isHr(line: String): Boolean {
        val t = line.trim().replace(" ", "")
        if (t.length < 3) return false
        return (t.all { it == '-' } || t.all { it == '*' } || t.all { it == '_' }) && !t.contains('\n')
    }

    private fun isListItem(line: String): Boolean {
        val t = line.trimStart()
        if (bulletStartRe.containsMatchIn(t)) return true
        if (orderedStartRe.containsMatchIn(t)) return true
        // 空任务项 "- [ ]"
        return taskOnlyRe.containsMatchIn(t)
    }

    private fun isTableStart(lines: List<String>, index: Int): Boolean {
        val header = lines.getOrNull(index)?.trim() ?: return false
        val sep = lines.getOrNull(index + 1)?.trim() ?: return false
        if (!header.contains('|')) return false
        return tableSepRe.matches(sep)
    }

    private fun splitRow(line: String): List<String> {
        var t = line.trim()
        if (t.startsWith("|")) t = t.substring(1)
        if (t.endsWith("|")) t = t.dropLast(1)
        return t.split('|').map { it.trim().trimEnd('*').trim() }
    }
}
