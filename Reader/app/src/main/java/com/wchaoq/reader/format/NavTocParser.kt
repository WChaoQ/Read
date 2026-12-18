package com.wchaoq.reader.format

/**
 * EPUB 目录的**层级**解析：
 * - EPUB 2：`toc.ncx` 里 `<navPoint>` 的嵌套深度就是层级；
 * - EPUB 3：`nav.xhtml` 里 `<ol>/<li>` 的嵌套深度就是层级。
 *
 * 旧实现用正则把 `<a href>` / `<text>+<content src>` 平铺成标签列表，
 * 卷/部/篇 → 章 → 节 的父子关系全部丢失。这里改成轻量标签扫描 + 栈，
 * 输出带 [TocEntry.level] 的先序列表（父节点一定排在其后代之前）。
 *
 * 刻意不依赖 `android.util.Xml`：目录文件通常只有几十 KB，物化标签节点的
 * 开销可忽略，换来纯 Kotlin 实现与可直接在 JVM 单测里验证的层级逻辑。
 */
data class TocEntry(
    val title: String,
    /** 层级深度，顶层为 0。 */
    val level: Int,
    /** zip 内规范化路径（不含 fragment）；「卷」这类分组节点可能为空。 */
    val path: String,
    /** href 中 `#` 之后的锚点，已做百分号解码，用于章内精确定位。 */
    val fragment: String,
)

object NavTocParser {

    private val tagRe = Regex("""<(/?)([A-Za-z][-A-Za-z0-9_:.]*)([^>]*?)(/?)>""", RegexOption.IGNORE_CASE)
    private val navTagRe = Regex("""<nav\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val commentRe = Regex("""<!--[\s\S]*?-->""")
    private val attrRe = Regex("""([A-Za-z_:][-A-Za-z0-9_:.]*)\s*=\s*("([^"]*)"|'([^']*)'|([^\s"'>]+))""")
    private val spaceRe = Regex("""\s+""")

    /** EPUB 2 的 toc.ncx：navPoint 栈的深度即层级，text/content 分别提供标题与地址。 */
    fun parseNcx(xml: String, baseDir: String): List<TocEntry> {
        val flat = ArrayList<EntryBuilder>()
        val stack = ArrayDeque<EntryBuilder>()
        var capture: EntryBuilder? = null
        for (n in tokenize(xml)) {
            val text = n.text
            if (text != null) {
                capture?.buf?.append(text)
                continue
            }
            when (n.tag) {
                "navpoint" -> if (!n.isEnd) {
                    val e = EntryBuilder(level = stack.size)
                    flat += e
                    stack.addLast(e)
                } else {
                    stack.removeLastOrNull()
                    capture = null
                }
                "text" -> if (!n.isEnd) {
                    // docTitle 里的 <text> 出现在 navMap 之前，此时栈为空，自然被忽略
                    capture = stack.lastOrNull()?.takeIf { it.title.isEmpty() }
                } else {
                    capture?.let { it.title = clean(it.buf.toString()) }
                    capture = null
                }
                "content" -> if (!n.isEnd) {
                    stack.lastOrNull()?.let { if (it.href.isEmpty()) it.href = n.attrs["src"].orEmpty() }
                }
            }
        }
        return flat.toEntries(baseDir)
    }

    /** EPUB 3 的 nav.xhtml：只取 toc 那个 <nav>，li 栈的深度即层级。 */
    fun parseNav(html: String, baseDir: String): List<TocEntry> {
        val flat = ArrayList<EntryBuilder>()
        val liStack = ArrayDeque<EntryBuilder>()
        // 每个 <ol> 进入时记下 li 栈深度，闭合时裁掉未写 </li> 的残留项，
        // 兼容少数省略结束标签的 XHTML，避免层级越堆越深。
        val listBase = ArrayDeque<Int>()
        var capture: EntryBuilder? = null
        for (n in tokenize(navScope(html))) {
            val text = n.text
            if (text != null) {
                capture?.buf?.append(text)
                continue
            }
            when (n.tag) {
                "ol", "ul" -> if (!n.isEnd) {
                    listBase.addLast(liStack.size)
                } else {
                    val base = listBase.removeLastOrNull() ?: 0
                    while (liStack.size > base) liStack.removeLast()
                    capture = null
                }
                "li" -> if (!n.isEnd) {
                    // 同一 <ol> 里若上一个 li 忘了写 </li>，新 li 是它的兄弟而非子节点：
                    // 先弹回该列表的基准深度，层级才不会越堆越深。
                    val base = listBase.lastOrNull() ?: 0
                    while (liStack.size > base) liStack.removeLast()
                    val e = EntryBuilder(level = liStack.size)
                    flat += e
                    liStack.addLast(e)
                } else {
                    liStack.removeLastOrNull()
                    capture = null
                }
                "a" -> if (!n.isEnd) {
                    liStack.lastOrNull()?.let { e ->
                        if (e.href.isEmpty()) e.href = n.attrs["href"].orEmpty()
                        if (e.title.isEmpty()) capture = e
                    }
                } else {
                    capture?.let { if (it.title.isEmpty()) it.title = clean(it.buf.toString()) }
                    capture = null
                }
                "span" -> if (!n.isEnd) {
                    // 没有链接的 <span> 是「卷 / 部」这类纯分组标题
                    val e = liStack.lastOrNull()
                    if (e != null && e.href.isEmpty() && e.title.isEmpty()) capture = e
                } else {
                    val e = liStack.lastOrNull()
                    if (e != null && e.href.isEmpty()) {
                        e.title = clean(e.buf.toString())
                        capture = null
                    }
                }
            }
        }
        return flat.toEntries(baseDir)
    }

    private fun List<EntryBuilder>.toEntries(baseDir: String): List<TocEntry> =
        mapNotNull { e ->
            // 容错：个别文件缺 </text> / </a> 时，用已收集的文本兜底收口标题
            val title = e.title.ifEmpty { clean(e.buf.toString()) }
            if (title.isEmpty()) return@mapNotNull null
            val (path, fragment) = splitHref(e.href, baseDir)
            TocEntry(title, e.level, path, fragment)
        }

    // ------------------------------------------------------------------ 扫描

    private class Node {
        var text: String? = null
        var tag: String = ""
        var isEnd: Boolean = false
        var attrs: Map<String, String> = emptyMap()
    }

    private class EntryBuilder(val level: Int) {
        var title: String = ""
        var href: String = ""
        val buf = StringBuilder()
    }

    private fun tokenize(input: String): List<Node> {
        val s = if (input.contains("<!--")) commentRe.replace(input, "") else input
        val out = ArrayList<Node>()
        var pos = 0
        for (m in tagRe.findAll(s)) {
            if (m.range.first > pos) out += Node().apply { text = s.substring(pos, m.range.first) }
            val end = m.groupValues[1] == "/"
            out += Node().apply {
                // 去掉命名空间前缀（ncx:navPoint），属性名仍保留前缀（xlink:href）
                tag = m.groupValues[2].substringAfter(':').lowercase()
                isEnd = end
                attrs = if (end) emptyMap() else parseAttrs(m.groupValues[3])
            }
            pos = m.range.last + 1
        }
        if (pos < s.length) out += Node().apply { text = s.substring(pos) }
        return out
    }

    private fun parseAttrs(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val out = HashMap<String, String>(4)
        for (m in attrRe.findAll(raw)) {
            val key = m.groupValues[1].lowercase()
            val value = m.groupValues[3].ifEmpty {
                m.groupValues[4].ifEmpty { m.groupValues[5] }
            }
            out[key] = HtmlBlocks.decode(value)
        }
        return out
    }

    /** 只取 epub:type="toc" 的 nav；识别不到时退而取第一个 nav，避免混入 landmarks/page-list。 */
    private fun navScope(html: String): String {
        var first: MatchResult? = null
        for (m in navTagRe.findAll(html)) {
            if (first == null) first = m
            val raw = m.value.substring(4, m.value.lastIndexOf('>').coerceAtLeast(4))
            val attrs = parseAttrs(raw)
            val marker = (attrs["epub:type"] ?: attrs["type"] ?: attrs["id"] ?: attrs["class"] ?: "").lowercase()
            if (marker.split(' ').any { it == "toc" }) return sliceNav(html, m)
        }
        return first?.let { sliceNav(html, it) } ?: html
    }

    private fun sliceNav(html: String, open: MatchResult): String {
        val close = html.indexOf("</nav>", open.range.last + 1, ignoreCase = true)
        return if (close > 0) html.substring(open.range.first, close + 6) else html.substring(open.range.first)
    }

    private fun splitHref(href: String, baseDir: String): Pair<String, String> {
        val raw = href.trim()
        if (raw.isEmpty()) return "" to ""
        val hash = raw.indexOf('#')
        val file = if (hash >= 0) raw.substring(0, hash) else raw
        val fragment = if (hash >= 0) percentDecode(raw.substring(hash + 1)) else ""
        val path = if (file.isEmpty()) "" else EpubBook.resolve(baseDir, file)
        return path to fragment
    }

    private fun clean(s: String): String = HtmlBlocks.decode(s).replace(spaceRe, " ").trim()

    /** 只把 %XX 还原成 UTF-8 字节；没有 % 时原样返回，不分配新串。 */
    private fun percentDecode(s: String): String {
        if (!s.contains('%')) return s
        val out = java.io.ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val hi = Character.digit(s[i + 1], 16)
                val lo = Character.digit(s[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    out.write(hi * 16 + lo)
                    i += 3
                    continue
                }
            }
            if (c.code < 0x80) {
                out.write(c.code)
            } else {
                val bytes = c.toString().toByteArray(Charsets.UTF_8)
                out.write(bytes, 0, bytes.size)
            }
            i++
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}


/**
 * Resolve each TOC entry to its own spine chapter or the first navigable descendant.
 * Entries are preorder-sorted, so a reverse stack walk keeps this O(n) even for
 * deeply nested or very large EPUB navigation documents.
 */
internal fun mapTocEntriesToChapterIndices(
    entries: List<TocEntry>,
    pathToChapter: Map<String, Int>,
): IntArray {
    data class Frame(val index: Int, val level: Int, var firstChapter: Int)

    val result = IntArray(entries.size) { -1 }
    val stack = ArrayDeque<Frame>()

    fun finishTop() {
        val frame = stack.removeLast()
        result[frame.index] = frame.firstChapter
        stack.lastOrNull()?.let { parent ->
            if (parent.firstChapter < 0 && frame.firstChapter >= 0) {
                parent.firstChapter = frame.firstChapter
            }
        }
    }

    entries.forEachIndexed { index, entry ->
        while (stack.lastOrNull()?.level?.let { it >= entry.level } == true) {
            finishTop()
        }
        val direct = entry.path.takeIf { it.isNotEmpty() }?.let(pathToChapter::get) ?: -1
        stack.addLast(Frame(index, entry.level, direct))
    }
    while (stack.isNotEmpty()) finishTop()
    return result
}
