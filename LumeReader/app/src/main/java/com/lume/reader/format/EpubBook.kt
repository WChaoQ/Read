package com.lume.reader.format

import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import android.util.Xml
import com.lume.reader.data.TocItem
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream

/**
 * 轻量 EPUB 2/3 解析：container.xml -> OPF(metadata/manifest/spine) -> nav.xhtml 或 toc.ncx。
 * 章节正文按需读取，图片等资源按需返回给原生渲染层。
 * 支持本地文件或 SAF 文件描述符（零拷贝直开源文件）。
 */
class EpubBook private constructor(
    private val zip: ZipChannel,
    private val pfd: ParcelFileDescriptor?,
) : Closeable {
    @Volatile private var closed = false
    private val manifest = LinkedHashMap<String, Item>()
    private val spineIds = mutableListOf<String>()

    /** 仅保留当前章与下一章：控制长篇 EPUB 的块对象驻留量，同时照顾最常见的向前续读。 */
    private val chapterCache = object : LinkedHashMap<Int, List<Block>>(3, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<Block>>?): Boolean = size > 3
    }

    /** 图片真实高宽比 LRU：防止包含数千张插图的 EPUB 让路径表无限增长。 */
    private val imageRatioCache = object : LinkedHashMap<String, Float>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean = size > 256
    }

    private val fullPathRe = Regex("""full-path\s*=\s*"([^"]+)"""")
    private val titleTagRe = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE)
    private val headingTagRe = Regex("<h[1-3][^>]*>([\\s\\S]*?)</h[1-3]>", RegexOption.IGNORE_CASE)
    private val tagRe = Regex("<[^>]+>")
    private val spaceRe = Regex("\\s+")
    private val embeddedStyleRe = Regex("<style\\b[^>]*>([\\s\\S]*?)</style>", RegexOption.IGNORE_CASE)
    private val linkTagRe = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val relAttrRe = Regex("""\\brel\\s*=\\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val hrefAttrRe = Regex("""\\bhref\\s*=\\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    var title: String? = null
        private set
    var author: String? = null
        private set
    var chapters: List<Chapter> = emptyList()
        private set
    /** 带层级的目录；解析不出有效目录时为空，由 ViewModel 回退到按章节生成。 */
    var tocItems: List<TocItem> = emptyList()
        private set
    var opfDir: String = ""
        private set
    var coverBytes: ByteArray? = null
        private set

    private data class Item(val id: String, val path: String, val mediaType: String, val properties: String)

    data class Chapter(val path: String, val title: String)

    init {
        val container = read("META-INF/container.xml")?.let { EpubTextDecoder.decode(it) }
        var opfPath = container?.let {
            fullPathRe.find(it)?.groupValues?.get(1)
        }
        if (opfPath.isNullOrEmpty()) opfPath = zip.names.firstOrNull { it.endsWith(".opf", true) }
        requireNotNull(opfPath) { "不是有效的 EPUB：缺少 OPF 文件" }

        opfDir = opfPath.substringBeforeLast('/', "")
        val opfBytes = read(opfPath) ?: error("EPUB 内容损坏")
        parseOpf(opfBytes)
    }

    // ---------------------------------------------------------------- 解析

    private fun parseOpf(bytes: ByteArray) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), null)
        var event = parser.eventType
        var navPath: String? = null
        var coverMetaId: String? = null
        var guideCover: String? = null
        var tocId: String? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val name = parser.name?.substringAfter(':') ?: ""
                when (name) {
                    "title" -> if (this.title == null) {
                        this.title = safeText(parser)?.takeIf { it.isNotBlank() }
                    }
                    "creator" -> if (this.author == null) {
                        this.author = safeText(parser)?.takeIf { it.isNotBlank() }
                    }
                    "item" -> {
                        val id = parser.getAttributeValue(null, "id") ?: ""
                        val href = parser.getAttributeValue(null, "href") ?: ""
                        val media = parser.getAttributeValue(null, "media-type") ?: ""
                        val props = parser.getAttributeValue(null, "properties") ?: ""
                        if (href.isNotEmpty()) {
                            val path = resolve(opfDir, href)
                            manifest[id] = Item(id, path, media, props)
                            if (props.contains("nav")) navPath = path
                        }
                    }
                    "spine" -> tocId = parser.getAttributeValue(null, "toc")
                    "itemref" -> parser.getAttributeValue(null, "idref")?.let { spineIds.add(it) }
                    "meta" -> if (parser.getAttributeValue(null, "name") == "cover") {
                        coverMetaId = parser.getAttributeValue(null, "content")
                    }
                    "reference" -> if (parser.getAttributeValue(null, "type") == "cover") {
                        guideCover = parser.getAttributeValue(null, "href")?.let { resolve(opfDir, it) }
                    }
                }
            }
            event = parser.next()
        }

        // 封面优先级：properties=cover-image > metadata cover id > guide reference
        val coverItem = manifest.values.firstOrNull { it.properties.contains("cover-image") }
            ?: coverMetaId?.let { manifest[it] }
        coverBytes = (coverItem?.path ?: guideCover)?.let { read(it) }

        // 目录：nav.xhtml > toc.ncx。两者都保留嵌套层级，供目录面板缩进与折叠。
        val nav = navPath?.let { parseNav(it) }.orEmpty()
        val entries = if (nav.isNotEmpty()) nav else {
            val ncxItem = manifest.values.firstOrNull { it.mediaType.contains("ncx") }
                ?: tocId?.let { manifest[it] }
            ncxItem?.let { parseNcx(it.path) }.orEmpty()
        }

        val byPath = HashMap<String, String>()
        entries.forEach { if (it.path.isNotEmpty()) byPath.putIfAbsent(it.path, it.title) }

        chapters = spineIds.mapNotNull { manifest[it] }
            .filter { it.mediaType.contains("html", true) || it.path.endsWith(".xhtml") || it.path.endsWith(".htm") || it.path.endsWith(".html") }
            .mapIndexed { index, item ->
                val label = byPath[item.path]?.takeIf { it.isNotBlank() }
                    ?: headingTitleOf(item.path)
                    ?: "第 ${index + 1} 节"
                Chapter(item.path, label)
            }

        tocItems = buildTocItems(entries, chapters)
    }

    private fun parseNav(path: String): List<TocEntry> {
        val html = read(path)?.let { EpubTextDecoder.decode(it) } ?: return emptyList()
        val base = path.substringBeforeLast('/', "")
        return NavTocParser.parseNav(html, base)
    }

    private fun parseNcx(path: String): List<TocEntry> {
        val xml = read(path)?.let { EpubTextDecoder.decode(it) } ?: return emptyList()
        val base = path.substringBeforeLast('/', "")
        return NavTocParser.parseNcx(xml, base)
    }

    /**
     * 把目录树映射到 spine 章节索引。
     * 「卷 / 部」这类分组节点可能没有自己的 content，反向回填取子树里第一个可跳转后代，
     * 点开分组也能落到该卷的起始章。目录路径与 spine 完全对不上时返回空，由上层回退。
     */
    private fun buildTocItems(entries: List<TocEntry>, chapters: List<Chapter>): List<TocItem> {
        if (entries.isEmpty()) return emptyList()
        val pathToChapter = HashMap<String, Int>()
        chapters.forEachIndexed { i, c -> pathToChapter.putIfAbsent(c.path, i) }
        val size = entries.size
        val chapterOf = IntArray(size) { -1 }
        for (i in size - 1 downTo 0) {
            val e = entries[i]
            val direct = if (e.path.isNotEmpty()) pathToChapter[e.path] else null
            if (direct != null) {
                chapterOf[i] = direct
            } else {
                for (j in i + 1 until size) {
                    if (entries[j].level <= e.level) break
                    if (chapterOf[j] >= 0) {
                        chapterOf[i] = chapterOf[j]
                        break
                    }
                }
            }
        }
        val items = entries.mapIndexed { i, e ->
            TocItem(
                title = e.title,
                level = e.level,
                anchor = "toc$i",
                chapterIndex = chapterOf[i].coerceAtLeast(0),
                id = "toc$i",
                fragment = e.fragment,
                navigable = chapterOf[i] >= 0,
            )
        }
        return if (items.any { it.navigable }) items else emptyList()
    }

    private fun headingTitleOf(path: String): String? {
        // 只读前 12KB，不再为取一个标题解压整章；charsetOf 会容忍前缀末尾被截断的多字节字符
        val bytes = zipReadPrefix(path, 12 * 1024) ?: return null
        val (charset, skip) = EpubTextDecoder.charsetOf(bytes)
        val head = String(bytes, skip, bytes.size - skip, charset)
        val titleTag = titleTagRe.find(head)
            ?.groupValues?.get(1)?.let { stripTags(it) }
        if (!titleTag.isNullOrBlank()) return titleTag
        val h = headingTagRe.find(head)
            ?.groupValues?.get(1)?.let { stripTags(it) }
        return h?.takeIf { it.isNotBlank() }
    }

    private fun zipReadPrefix(path: String, max: Int): ByteArray? =
        resolveName(path)?.let { zip.readPrefix(it, max) }

    // ---------------------------------------------------------------- 内容

    /** 返回章节 <body> 内的 HTML。 */
    fun chapterBody(index: Int): String {
        val chapter = chapters.getOrNull(index) ?: return ""
        val raw = read(chapter.path)?.let { EpubTextDecoder.decode(it) } ?: return ""
        return raw
    }

    /** 直接把章节解析成原生排版块，图片路径保留为 zip 内相对路径。带 LRU 缓存。 */
    fun chapterBlocks(index: Int): List<Block> {
        if (closed) return emptyList()
        // 只在查表/写入时短暂持锁；解压与 HTML 解析是耗时操作，放到锁外，
        // 这样后台预取相邻章不会阻塞当前章的读取（预取与翻章常并发发生）。
        synchronized(chapterCache) { chapterCache[index]?.let { return it } }
        val chapter = chapters.getOrNull(index) ?: return emptyList()
        val raw = read(chapter.path)?.let { EpubTextDecoder.decode(it) } ?: return emptyList()
        val dir = chapter.path.substringBeforeLast('/', "")
        val styles = chapterStyles(raw, dir)
        val parsed = HtmlBlocks.parse(raw, dir, styles)
        // 补上图片真实高宽比：默认 0.66 会把竖图压扁、横图拉高，分页预留与显示都会错
        val blocks = if (parsed.any { it.kind == BlockKind.IMAGE }) {
            parsed.map { b ->
                val p = b.imagePath
                if (b.kind == BlockKind.IMAGE && !p.isNullOrEmpty()) {
                    val r = imageRatioOf(p)
                    if (r > 0f) b.copy(imageRatio = r) else b
                } else b
            }
        } else parsed
        if (closed) return emptyList()
        synchronized(chapterCache) {
            if (closed) return emptyList()
            // 并发预取可能已经填好同一章，保留先到者，避免重复对象
            chapterCache[index]?.let { return it }
            chapterCache[index] = blocks
        }
        return blocks
    }

    /**
     * EPUB 的样式表与 XHTML 分开存放。读取当前章节引用的内嵌/外链 CSS，
     * 交给轻量样式解析器处理常见文本样式；不把整本书的 CSS 常驻内存。
     */
    private fun chapterStyles(html: String, baseDir: String): String {
        val out = StringBuilder()
        embeddedStyleRe.findAll(html).forEach { match ->
            out.append(match.groupValues[1]).append('\n')
        }
        for (tag in linkTagRe.findAll(html)) {
            val rawTag = tag.value
            val rel = relAttrRe.find(rawTag)?.groupValues?.get(1).orEmpty()
            if (!rel.split(Regex("\\s+")).any { it.equals("stylesheet", true) }) continue
            val href = hrefAttrRe.find(rawTag)?.groupValues?.get(1) ?: continue
            val path = resolve(baseDir, href)
            if (path.isBlank() || path.startsWith("http", true)) continue
            read(path)?.let { bytes ->
                out.append(EpubTextDecoder.decode(bytes)).append('\n')
            }
        }
        return out.toString()
    }

    /** 只读图片文件头拿尺寸，不解码整张位图；结果按路径缓存。 */
    private fun imageRatioOf(path: String): Float {
        synchronized(imageRatioCache) { imageRatioCache[path]?.let { return it } }
        val head = zipReadPrefix(path, 64 * 1024) ?: return 0f
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(head, 0, head.size, opts) }
        val r = if (opts.outWidth > 0 && opts.outHeight > 0) {
            (opts.outHeight.toFloat() / opts.outWidth).coerceIn(0.15f, 2.4f)
        } else 0f
        synchronized(imageRatioCache) { imageRatioCache[path] = r }
        return r
    }

    fun read(path: String): ByteArray? =
        if (closed) null else resolveName(path)?.let { zip.read(it) }

    /**
     * 图片比章节正文更容易造成瞬时内存峰值。先检查 ZIP 中声明的解压大小，
     * 超过 32 MiB 的单张资源不进入位图解码链路，避免一次异常图片吃掉大量内存。
     */
    fun readImage(path: String): ByteArray? {
        if (closed) return null
        val name = resolveName(path) ?: return null
        val size = zip.entrySize(name) ?: return null
        val compressed = zip.entryCompressedSize(name) ?: return null
        if (size !in 1..MAX_IMAGE_ENTRY_BYTES || compressed !in 1..MAX_IMAGE_ENTRY_BYTES) return null
        return zip.read(name)
    }

    /** 把 src 路径映射到 zip 里的实际条目名，兼容 URL 编码与大小写偏差。 */
    private fun resolveName(path: String): String? {
        val name = path.trimStart('/')
        if (name in zip.names) return name
        val decoded = percentDecode(name)
        if (decoded in zip.names) return decoded
        return zip.names.firstOrNull {
            it.equals(name, ignoreCase = true) || it.equals(decoded, ignoreCase = true)
        }
    }

    fun mimeOf(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "webp" -> "image/webp"
        "css" -> "text/css"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "xhtml", "html", "htm" -> "application/xhtml+xml"
        else -> "application/octet-stream"
    }

    override fun close() {
        if (closed) return
        closed = true
        synchronized(chapterCache) { chapterCache.clear() }
        synchronized(imageRatioCache) { imageRatioCache.clear() }
        runCatching { zip.close() }
        runCatching { pfd?.close() }
    }

    // ---------------------------------------------------------------- 工具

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

    private fun stripTags(html: String): String = html
        .replace(tagRe, "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(spaceRe, " ")
        .trim()

    private fun safeText(parser: XmlPullParser): String? = runCatching { parser.nextText() }.getOrNull()

    companion object {
        private const val MAX_IMAGE_ENTRY_BYTES = 32L * 1024L * 1024L

        fun open(pfd: ParcelFileDescriptor): EpubBook {
            val channel = FileInputStream(pfd.fileDescriptor).channel
            val zip = ZipChannel(channel)
            return try {
                EpubBook(zip, pfd)
            } catch (t: Throwable) {
                runCatching { zip.close() }
                runCatching { pfd.close() }
                throw t
            }
        }

        fun open(file: File): EpubBook = open(
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        )

        fun resolve(baseDir: String, href: String): String {
            val clean = href.substringBefore('#').trim()
            if (clean.isEmpty()) return ""
            if (clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("data:")) return clean
            val raw = if (baseDir.isBlank()) clean else "$baseDir/$clean"
            return normalize(raw)
        }

        fun normalize(path: String): String {
            val stack = ArrayDeque<String>()
            path.split('/').forEach { seg ->
                when (seg) {
                    "", "." -> Unit
                    ".." -> if (stack.isNotEmpty()) stack.removeLast()
                    else -> stack.addLast(seg)
                }
            }
            return stack.joinToString("/")
        }
    }
}
