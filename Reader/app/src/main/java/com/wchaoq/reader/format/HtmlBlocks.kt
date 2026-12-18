package com.wchaoq.reader.format

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/** 会产出一个排版块的标签：其 id 可充当 EPUB 目录 `#fragment` 的章内锚点。 */
private val anchorBlockTags = setOf(
    "p", "div", "section", "article", "main", "header", "footer", "aside",
    "center", "figure", "figcaption", "dd", "dt",
    "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "li", "pre",
    "table", "hr", "img", "image",
)

/**
 * 轻量 XHTML -> 结构化块，供 EPUB 章节使用。
 * 只识别阅读真正需要的标签，遇到未知标签按透明容器处理，保证不丢正文。
 *
 * 解析全程流式：预处理只产出一份字符串，分词不物化整章 token 列表，
 * 因此大章节的内存峰值与临时对象数量都显著低于「多次 replace + 全量 List<Tok>」。
 */
object HtmlBlocks {

    private val bodyOpenRe = Regex("<body[^>]*>", RegexOption.IGNORE_CASE)
    private val imageTagRe = Regex("""<image\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val attrRe = Regex("""([A-Za-z_:][-A-Za-z0-9_:.]*)\s*=\s*("([^"]*)"|'([^']*)'|([^\s"'>]+))""")

    fun parse(
        html: String,
        baseDir: String = "",
        imageRatioResolver: ((String) -> Float?)? = null,
    ): List<Block> {
        val cleaned = preprocess(html)
        val out = mutableListOf<Block>()
        val state = State(out, baseDir, imageRatioResolver)
        forEachToken(cleaned) { state.onToken(it) }
        state.flush()
        return out.filter { b ->
            b.kind != BlockKind.PARAGRAPH || b.text.text.isNotBlank()
        }
    }

    // ------------------------------------------------------------------ 预处理

    /**
     * 单次线性扫描：剔除 script/style/head/svg 与 link/meta，只保留 body 内容。
     * 旧实现先对整份 raw 做一次 replace（生成一份等长副本），再 substring 出 body
     * （又一份副本）；这里边扫边写，只产生最终结果一份字符串。
     * svg 内的 <image> 会转成 <img>，让 EPUB3 常见的封面/插图能显示，
     * 同时不把矢量文字当成正文重复渲染。
     */
    fun preprocess(raw: String): String {
        val open = bodyOpenRe.find(raw)
        val start = if (open != null) open.range.last + 1 else 0
        var end = raw.length
        if (open != null) {
            val close = raw.lastIndexOf("</body>", ignoreCase = true)
            if (close > start) end = close
        }
        if (end <= start) return ""
        val sb = StringBuilder(end - start)
        var i = start
        while (i < end) {
            val c = raw[i]
            if (c != '<') {
                sb.append(c)
                i++
                continue
            }
            if (raw.startsWith("<!--", i)) {
                val e = raw.indexOf("-->", i + 4)
                i = if (e < 0 || e + 3 > end) end else e + 3
                continue
            }
            if (raw.startsWith("<!", i) || raw.startsWith("<?", i)) {
                val e = raw.indexOf('>', i)
                i = if (e < 0 || e >= end) end else e + 1
                continue
            }
            val isEnd = raw.startsWith("</", i)
            val nameStart = i + if (isEnd) 2 else 1
            if (nameStart >= end || !raw[nameStart].isLetter()) {
                sb.append(c)
                i++
                continue
            }
            var j = nameStart
            while (j < end && (raw[j].isLetterOrDigit() || raw[j] == '-' || raw[j] == ':')) j++
            val name = raw.substring(nameStart, j).lowercase()
            val gt = tagEnd(raw, j, end)

            when {
                !isEnd && (name == "link" || name == "meta") -> i = minOf(gt + 1, end)
                !isEnd && (name == "script" || name == "style" || name == "head") -> {
                    val closing = "</$name>"
                    val e = raw.indexOf(closing, gt + 1, ignoreCase = true)
                    i = if (e < 0 || e >= end) end else minOf(e + closing.length, end)
                }
                !isEnd && name == "svg" -> {
                    val closing = "</svg>"
                    val svgEnd = raw.indexOf(closing, gt + 1, ignoreCase = true)
                        .let { if (it < 0 || it > end) end else it }
                    if (svgEnd > gt + 1) {
                        for (m in imageTagRe.findAll(raw.subSequence(gt + 1, svgEnd))) {
                            val attrs = parseAttrs(m.value)
                            val href = attrs["xlink:href"] ?: attrs["href"] ?: attrs["src"] ?: continue
                            val safe = href.replace("&", "&amp;").replace("\"", "&quot;")
                            sb.append("<img src=\"").append(safe).append("\"/>")
                        }
                    }
                    i = minOf(svgEnd + closing.length, end)
                }
                else -> {
                    // 普通标签原样保留（含属性），交给分词器处理
                    val stop = minOf(gt + 1, end)
                    sb.append(raw, i, stop)
                    i = stop
                }
            }
        }
        return sb.toString()
    }

    /** 返回 '>' 的下标（跳过引号内的 >）；找不到返回 limit。 */
    private fun tagEnd(s: String, from: Int, limit: Int): Int {
        var k = from
        var quote = 0.toChar()
        while (k < limit) {
            val ch = s[k]
            if (quote != 0.toChar()) {
                if (ch == quote) quote = 0.toChar()
            } else if (ch == '"' || ch == '\'') {
                quote = ch
            } else if (ch == '>') {
                return k
            }
            k++
        }
        return limit
    }

    // ------------------------------------------------------------------ 分词

    private enum class TokType { START, END, TEXT }

    /** 可复用实例：消费是同步的（State 立刻读完字段），整章只分配一个对象。 */
    private class Tok {
        var type: TokType = TokType.TEXT
        var name: String = ""
        var attrs: Map<String, String> = emptyMap()
        var text: String = ""
    }

    /** 边扫描边回调，不再物化上千个 Tok 与属性 Map 到 List 里。 */
    private fun forEachToken(html: String, consume: (Tok) -> Unit) {
        val tok = Tok()
        val sb = StringBuilder()
        val n = html.length
        var i = 0

        fun flushText() {
            if (sb.isNotEmpty()) {
                tok.type = TokType.TEXT
                tok.name = ""
                tok.attrs = emptyMap()
                tok.text = sb.toString()
                consume(tok)
                sb.setLength(0)
            }
        }

        while (i < n) {
            val c = html[i]
            if (c != '<') {
                sb.append(c)
                i++
                continue
            }
            if (html.startsWith("<!--", i)) {
                val end = html.indexOf("-->", i + 4)
                i = if (end < 0) n else end + 3
                continue
            }
            if (html.startsWith("<!", i) || html.startsWith("<?", i)) {
                val end = html.indexOf('>', i)
                i = if (end < 0) n else end + 1
                continue
            }
            val isEnd = html.startsWith("</", i)
            val nameStart = i + if (isEnd) 2 else 1
            if (nameStart >= n || !html[nameStart].isLetter()) {
                sb.append(c)
                i++
                continue
            }
            var j = nameStart
            while (j < n && (html[j].isLetterOrDigit() || html[j] == '-' || html[j] == ':')) j++
            val name = html.substring(nameStart, j).lowercase()
            val gt = tagEnd(html, j, n)
            val rawAttrs = html.substring(j, minOf(gt, n))
            flushText()
            tok.type = if (isEnd) TokType.END else TokType.START
            tok.name = name
            tok.attrs = if (isEnd) emptyMap() else parseAttrs(rawAttrs)
            tok.text = ""
            consume(tok)
            i = minOf(gt + 1, n)
        }
        flushText()
    }

    private fun parseAttrs(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val out = HashMap<String, String>(4)
        for (m in attrRe.findAll(raw)) {
            val key = m.groupValues[1].lowercase()
            val value = m.groupValues[3].ifEmpty {
                m.groupValues[4].ifEmpty { m.groupValues[5] }
            }
            out[key] = decode(value)
        }
        return out
    }

    /** 把 \t\n\r 与连续空格压成单个空格；绝大多数文本节点直接原样返回，不分配新串。 */
    private fun collapse(s: String): String {
        if (s.isEmpty()) return s
        var need = false
        var prevSpace = false
        for (c in s) {
            val sp = c == ' ' || c == '\t' || c == '\n' || c == '\r'
            if (sp && (prevSpace || c != ' ')) {
                need = true
                break
            }
            prevSpace = sp
        }
        if (!need) return s
        val sb = StringBuilder(s.length)
        var pending = false
        for (c in s) {
            val sp = c == ' ' || c == '\t' || c == '\n' || c == '\r'
            if (sp) {
                pending = true
            } else {
                if (pending) sb.append(' ')
                pending = false
                sb.append(c)
            }
        }
        if (pending) sb.append(' ')
        return sb.toString()
    }

    // ------------------------------------------------------------------ 组装

    private class State(
        val out: MutableList<Block>,
        val baseDir: String,
        private val imageRatioResolver: ((String) -> Float?)?,
    ) {

        private var kind: BlockKind? = null
        private var headingLevel = 0
        private var builder = AnnotatedString.Builder()
        private var hasContent = false

        /** 最近遇到的块级元素 id，由下一个产出的块消费，实现目录 #fragment 定位。 */
        private var nextAnchor: String? = null

        private fun Block.withAnchor(): Block {
            val a = nextAnchor ?: return this
            nextAnchor = null
            return copy(anchor = a)
        }

        private var inPre = false
        private val preText = StringBuilder()

        private val listStack = ArrayDeque<ListCtx>()
        private var pendingItemMarker: String? = null
        private var itemDepth = 0

        private data class ListCtx(val ordered: Boolean, var index: Int)

        /** 行内样式用「显式区间」记录，不依赖 builder 的 push/pop 栈：
         * 块结束时一次性收口，标签跨块或未闭合都不会丢样式、也不会污染下一块。 */
        private data class OpenStyle(val style: SpanStyle, val start: Int)
        private data class OpenLink(val url: String, val start: Int)
        private val openStyles = ArrayDeque<OpenStyle>()
        private val openLinks = ArrayDeque<OpenLink>()

        private var tableRows: MutableList<List<String>>? = null
        private var tableRow: MutableList<String>? = null
        private val cellText = StringBuilder()
        private var inCell = false

        fun flush() {
            if (inPre) return
            closeAllInline()
            val k = kind
            if (k == null) {
                resetBuilder()
                return
            }
            val built = builder.toAnnotatedString()
            if (built.text.isNotBlank()) {
                val annotated = trimAnnotated(built)
                when (k) {
                    BlockKind.LIST -> out += Block(
                        BlockKind.LIST,
                        annotated,
                        level = itemDepth.coerceAtMost(3),
                        marker = pendingItemMarker,
                    ).withAnchor()
                    BlockKind.HEADING -> out += Block(k, annotated, level = headingLevel.coerceIn(1, 6)).withAnchor()
                    else -> out += Block(k, annotated).withAnchor()
                }
            }
            kind = null
            headingLevel = 0
            pendingItemMarker = null
            resetBuilder()
        }

        private fun resetBuilder() {
            builder = AnnotatedString.Builder()
            hasContent = false
            openStyles.clear()
            openLinks.clear()
        }

        private fun closeAllInline() {
            val end = builder.length
            while (openStyles.isNotEmpty()) {
                val s = openStyles.removeLast()
                if (end > s.start) builder.addStyle(s.style, s.start, end)
            }
            while (openLinks.isNotEmpty()) {
                val l = openLinks.removeLast()
                if (l.url.isNotEmpty() && end > l.start) {
                    builder.addStringAnnotation("url", l.url, l.start, end)
                }
            }
        }

        private fun openStyle(style: SpanStyle) {
            openStyles.addLast(OpenStyle(style, builder.length))
        }

        private fun closeStyle() {
            val s = openStyles.removeLastOrNull() ?: return
            val end = builder.length
            if (end > s.start) builder.addStyle(s.style, s.start, end)
        }

        private fun closeLink() {
            val l = openLinks.removeLastOrNull() ?: return
            val end = builder.length
            if (l.url.isNotEmpty() && end > l.start) {
                builder.addStringAnnotation("url", l.url, l.start, end)
            }
        }

        private fun trimAnnotated(src: AnnotatedString): AnnotatedString {
            val start = src.text.indexOfFirst { !it.isWhitespace() }
            if (start < 0) return AnnotatedString("")
            val end = src.text.indexOfLast { !it.isWhitespace() } + 1
            return src.subSequence(start, end)
        }

        fun onToken(t: Tok) {
            when (t.type) {
                TokType.TEXT -> onText(t.text)
                TokType.START -> onStart(t)
                TokType.END -> onEnd(t.name)
            }
        }

        private fun onText(raw: String) {
            val text = decode(raw)
            if (text.isEmpty()) return
            if (inPre) {
                preText.append(text)
                return
            }
            // 表格单元格只收集纯文本，不进正文 builder，避免把 <p>/<em> 变成段落块
            if (tableRows != null) {
                if (inCell) cellText.append(collapse(text))
                return
            }
            if (kind == null) {
                if (text.isBlank()) return
                kind = BlockKind.PARAGRAPH
            }
            val collapsed = collapse(text)
            if (collapsed.isBlank() && !hasContent) return
            builder.append(collapsed)
            hasContent = true
        }

        private fun onStart(t: Tok) {
            val attrs = t.attrs
            if (tableRows != null) { // 表格内部的标签不参与正文块构建

                when (t.name) {
                    "tr" -> {
                        finishCell()
                        tableRow = mutableListOf()
                    }
                    "td", "th" -> {
                        finishCell()
                        if (tableRow == null) tableRow = mutableListOf()
                        cellText.setLength(0)
                        inCell = true
                    }
                    "br" -> cellText.append(' ')
                }
                return
            }
            // 块级元素的 id 成为下一个产出块的锚点：目录里的 #fragment
            // 可精确落到该小节，而不是一律跳到章节开头。
            val id = attrs["id"]?.takeIf { it.isNotBlank() }
            if (id != null && t.name in anchorBlockTags) {
                flush()
                nextAnchor = id
            }
            when (t.name) {
                "table" -> {
                    flush()
                    tableRows = mutableListOf()
                    tableRow = null
                    inCell = false
                }
                "p", "div", "section", "article", "main", "header", "footer", "aside",
                "center", "figure", "figcaption", "dd", "dt" -> {
                    flush()
                    kind = BlockKind.PARAGRAPH
                }
                "h1", "h2", "h3", "h4", "h5", "h6" -> {
                    flush()
                    kind = BlockKind.HEADING
                    headingLevel = t.name.substring(1).toInt()
                }
                "blockquote" -> {
                    flush()
                    kind = BlockKind.QUOTE
                }
                "ul", "ol" -> {
                    flush()
                    listStack.addLast(ListCtx(ordered = t.name == "ol", index = 0))
                }
                "li" -> {
                    flush()
                    val ctx = listStack.lastOrNull()
                    itemDepth = (listStack.size - 1).coerceAtLeast(0)
                    pendingItemMarker = when {
                        ctx == null -> "•"
                        ctx.ordered -> "${++ctx.index}."
                        else -> "•"
                    }
                    kind = BlockKind.LIST
                }
                "pre" -> {
                    flush()
                    inPre = true
                    preText.setLength(0)
                }
                "hr" -> {
                    flush()
                    out += Block(BlockKind.RULE).withAnchor()
                }
                "br" -> if (inPre) preText.append('\n') else builder.append('\n')
                "img" -> emitImage(attrs["src"], attrs)
                // EPUB3 的 <image> 常见于 svg 容器，也可能独立出现
                "image" -> emitImage(attrs["xlink:href"] ?: attrs["href"] ?: attrs["src"], attrs)
                "a" -> openLinks.addLast(OpenLink(attrs["href"].orEmpty(), builder.length))
                "b", "strong" -> openStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                "i", "em" -> openStyle(SpanStyle(fontStyle = FontStyle.Italic))
                "u" -> openStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                "s", "del", "strike" -> openStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                "code", "tt", "kbd", "samp" -> openStyle(SpanStyle(fontFamily = FontFamily.Monospace))
                else -> Unit
            }
        }

        private fun onEnd(name: String) {
            if (tableRows != null) {
                when (name) {
                    "td", "th" -> finishCell()
                    "tr" -> {
                        finishCell()
                        tableRow?.let { tableRows?.add(it) }
                        tableRow = null
                    }
                    "table" -> {
                        finishCell()
                        tableRow?.let { tableRows?.add(it) }
                        val rows = tableRows.orEmpty()
                        tableRows = null
                        tableRow = null
                        inCell = false
                        flush()
                        if (rows.isNotEmpty()) out += Block(BlockKind.TABLE, rows = padRows(rows)).withAnchor()
                    }
                }
                return
            }
            when (name) {
                "p", "div", "section", "article", "main", "header", "footer", "aside",
                "center", "figure", "figcaption", "dd", "dt", "blockquote",
                "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol" -> {
                    flush()
                    if (name == "ul" || name == "ol") listStack.removeLastOrNull()
                }
                "pre" -> {
                    inPre = false
                    val code = preText.toString().trim('\n')
                    preText.setLength(0)
                    if (code.isNotBlank()) out += Block(BlockKind.CODE, AnnotatedString(code)).withAnchor()
                }
                "b", "strong", "i", "em", "u", "s", "del", "strike", "code", "tt", "kbd", "samp" -> closeStyle()
                "a" -> closeLink()
                else -> Unit
            }
        }

        /** 补齐列数，TableBlockView 的 weight 布局才不会因行列不齐而错位。 */
        private fun padRows(rows: List<List<String>>): List<List<String>> {
            val max = rows.maxOfOrNull { it.size } ?: return rows
            if (rows.all { it.size == max }) return rows
            return rows.map { r ->
                if (r.size == max) r else r + List(max - r.size) { "" }
            }
        }

        private fun finishCell() {
            if (!inCell) return
            val text = collapse(cellText.toString()).trim()
            (tableRow ?: mutableListOf<String>().also { tableRow = it }).add(text)
            cellText.setLength(0)
            inCell = false
        }

        private fun emitImage(src: String?, attrs: Map<String, String>) {
            val path = resolve(src ?: return)
            if (path.isEmpty()) return
            flush()
            val ratio = ratioOf(attrs).takeIf { it != 0.66f }
                ?: imageRatioResolver?.invoke(path)?.takeIf { it.isFinite() && it > 0f }
                ?: 0.66f
            out += Block(BlockKind.IMAGE, imagePath = path, imageRatio = ratio).withAnchor()
        }

        private fun resolve(src: String): String {
            val clean = src.substringBefore('#').trim()
            if (clean.isEmpty()) return ""
            if (clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("data:")) return ""
            val raw = if (clean.startsWith("/")) clean.trimStart('/')
            else if (baseDir.isEmpty()) clean
            else "$baseDir/$clean"
            return normalize(raw)
        }

        private fun normalize(path: String): String {
            val parts = ArrayList<String>()
            path.split('/').forEach { seg ->
                when (seg) {
                    "", "." -> Unit
                    ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                    else -> parts += seg
                }
            }
            return parts.joinToString("/")
        }
    }

    private fun ratioOf(attrs: Map<String, String>): Float {
        val w = attrs["width"]?.filter { it.isDigit() }?.toFloatOrNull()
        val h = attrs["height"]?.filter { it.isDigit() }?.toFloatOrNull()
        if (w != null && h != null && w > 0f && h > 0f) return (h / w).coerceIn(0.2f, 2.0f)
        return 0.66f
    }

    fun decode(s: String): String {
        if (!s.contains('&')) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '&') {
                sb.append(c)
                i++
                continue
            }
            val end = s.indexOf(';', i + 1)
            if (end < 0 || end - i > 10) {
                sb.append(c)
                i++
                continue
            }
            val entity = s.substring(i + 1, end)
            val decoded = when {
                entity == "nbsp" -> " "
                entity == "amp" -> "&"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity == "quot" -> "\""
                entity == "apos" -> "'"
                entity == "hellip" -> "…"
                entity == "mdash" -> "—"
                entity == "ndash" -> "–"
                entity == "ldquo" -> "“"
                entity == "rdquo" -> "”"
                entity == "lsquo" -> "‘"
                entity == "rsquo" -> "’"
                entity == "middot" -> "·"
                entity == "ensp" || entity == "emsp" || entity == "thinsp" -> " "
                entity == "zwnj" || entity == "zwj" -> ""
                entity.startsWith("#x") || entity.startsWith("#X") ->
                    entity.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                entity.startsWith("#") ->
                    entity.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                else -> null
            }
            if (decoded != null) {
                sb.append(decoded)
                i = end + 1
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
