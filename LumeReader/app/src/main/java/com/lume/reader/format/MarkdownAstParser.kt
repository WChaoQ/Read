package com.lume.reader.format

import android.net.Uri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.Color
import com.lume.reader.data.TocItem
import org.commonmark.Extension
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.footnotes.FootnotesExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

/**
 * CommonMark/GFM AST -> native reader blocks.
 * No HTML document is generated and no WebView is involved.
 */
object MarkdownAstParser {
    private val extensions: List<Extension> = listOf(
        TablesExtension.create(),
        StrikethroughExtension.create(),
        AutolinkExtension.create(),
        FootnotesExtension.create(),
        TaskListItemsExtension.create(),
    )
    private val parser by lazy { Parser.builder().extensions(extensions).build() }

    fun parse(source: String): RichDoc {
        val normalized = source.replace("\r\n", "\n").replace('\r', '\n')
        val svgAssets = linkedMapOf<String, String>()
        val markExpanded = Regex("""(?is)<mark>(.*?)</mark>""").replace(normalized) { "==" + it.groupValues[1] + "==" }
        val prepared = extractEmbeddedSvg(markExpanded, svgAssets)
        val document = parser.parse(prepared)
        val blocks = mutableListOf<Block>()
        val toc = mutableListOf<TocItem>()
        var headingSequence = 0
        appendBlocks(document, blocks, toc, svgAssets, nextHeading = { headingSequence++ })
        val title = toc.firstOrNull { it.level == 1 }?.title ?: toc.firstOrNull()?.title
        return RichDoc(
            blocks = blocks,
            toc = toc.filter { it.level <= 3 },
            title = title,
            words = normalized.length,
            rawMarkdown = normalized,
        )
    }

    private fun appendBlocks(
        parent: Node,
        out: MutableList<Block>,
        toc: MutableList<TocItem>,
        svgAssets: Map<String, String>,
        nextHeading: () -> Int,
        quote: Boolean = false,
    ) {
        var node = parent.firstChild
        while (node != null) {
            when (node) {
                is Heading -> {
                    val text = inline(node)
                    val title = text.text.trim()
                    if (title.isNotEmpty()) {
                        val sequence = nextHeading()
                        val anchor = "h$sequence"
                        out += Block(BlockKind.HEADING, text, level = node.level, anchor = anchor)
                        toc += TocItem(title = title, level = node.level, anchor = anchor)
                    }
                }
                is Paragraph -> {
                    val plain = plainText(node).trim()
                    val svg = svgAssets[plain]
                    val onlyImage = node.firstChild as? Image
                    if (svg != null) {
                        out += Block(BlockKind.IMAGE, rawContent = svg, imageRatio = svgRatio(svg))
                    } else if (onlyImage != null && onlyImage.next == null) {
                        out += Block(
                            BlockKind.IMAGE,
                            AnnotatedString(plain),
                            imagePath = onlyImage.destination,
                            imageRatio = 0.72f,
                        )
                    } else if (plain.isNotEmpty()) {
                        val math = plain.startsWith("\$\$") && plain.endsWith("\$\$") && plain.length > 4
                        out += if (math) {
                            Block(BlockKind.CODE, AnnotatedString(plain.removePrefix("\$\$").removeSuffix("\$\$").trim()), codeLang = "math")
                        } else {
                            Block(if (quote) BlockKind.QUOTE else BlockKind.PARAGRAPH, inline(node))
                        }
                    }
                }
                is FencedCodeBlock -> {
                    val lang = node.info?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
                    out += Block(BlockKind.CODE, AnnotatedString(node.literal.orEmpty().trimEnd()), codeLang = lang)
                }
                is IndentedCodeBlock -> {
                    out += Block(BlockKind.CODE, AnnotatedString(node.literal.orEmpty().trimEnd()), codeLang = null)
                }
                is BlockQuote -> appendBlocks(node, out, toc, svgAssets, nextHeading, quote = true)
                is ThematicBreak -> out += Block(BlockKind.RULE)
                is HtmlBlock -> appendHtml(node.literal.orEmpty(), out)
                else -> when (node.javaClass.simpleName) {
                    "BulletList", "OrderedList" -> appendList(node, out, toc, nextHeading, 0)
                    "TableBlock" -> appendTable(node, out)
                    "FootnoteDefinition" -> {
                        val value = plainText(node).trim()
                        if (value.isNotEmpty()) out += Block(BlockKind.QUOTE, AnnotatedString(value))
                    }
                    else -> if (node.firstChild != null) appendBlocks(node, out, toc, svgAssets, nextHeading, quote)
                }
            }
            node = node.next
        }
    }

    private fun appendList(
        list: Node,
        out: MutableList<Block>,
        toc: MutableList<TocItem>,
        nextHeading: () -> Int,
        level: Int,
    ) {
        val ordered = list.javaClass.simpleName == "OrderedList"
        var item = list.firstChild
        var number = 1
        while (item != null) {
            if (item.javaClass.simpleName == "ListItem") {
                var child = item.firstChild
                var task: String? = null
                var firstParagraph: Node? = null
                while (child != null) {
                    if (child.javaClass.simpleName == "TaskListItemMarker") task = "☐"
                    if (child is Paragraph && firstParagraph == null) firstParagraph = child
                    child = child.next
                }
                if (firstParagraph != null) {
                    val raw = inline(firstParagraph)
                    val checked = taskMarker(item)
                    val marker = when {
                        checked == "checked" -> "☑"
                        checked == "unchecked" -> "☐"
                        task != null -> task
                        ordered -> "$number."
                        else -> "•"
                    }
                    out += Block(BlockKind.LIST, raw, level = level, marker = marker)
                    number++
                }
                child = item.firstChild
                while (child != null) {
                    if (child.javaClass.simpleName == "BulletList" || child.javaClass.simpleName == "OrderedList") {
                        appendList(child, out, toc, nextHeading, level + 1)
                    }
                    child = child.next
                }
            }
            item = item.next
        }
    }

    private fun taskMarker(item: Node): String? {
        val text = plainText(item).trimStart()
        return when {
            text.startsWith("[x]", true) -> "checked"
            text.startsWith("[ ]") -> "unchecked"
            else -> null
        }
    }

    private fun appendTable(table: Node, out: MutableList<Block>) {
        val rows = mutableListOf<List<String>>()
        fun collectRows(parent: Node) {
            var row = parent.firstChild
            while (row != null) {
                if (row.javaClass.simpleName == "TableRow") {
                    val cells = mutableListOf<String>()
                    var cell = row.firstChild
                    while (cell != null) {
                        if (cell.javaClass.simpleName == "TableCell") cells += plainText(cell).trim()
                        cell = cell.next
                    }
                    rows += cells
                } else if (row.firstChild != null) {
                    collectRows(row)
                }
                row = row.next
            }
        }
        collectRows(table)
        if (rows.isNotEmpty()) {
            val width = rows.maxOf { it.size }
            out += Block(BlockKind.TABLE, rows = rows.map { row -> List(width) { row.getOrElse(it) { "" } } })
        }
    }

    private fun extractEmbeddedSvg(source: String, assets: MutableMap<String, String>): String {
        var prepared = Regex("""(?is)<svg\b.*?</svg\s*>""").replace(source) { match ->
            val marker = "LUME_NATIVE_SVG_" + assets.size
            assets[marker] = match.value
            "\n\n$marker\n\n"
        }
        val dataImage = Regex("""(?is)<img\b[^>]*src=["']data:image/svg\+xml;utf8,([^"']+)["'][^>]*>""")
        prepared = dataImage.replace(prepared) { match ->
            val marker = "LUME_NATIVE_SVG_" + assets.size
            val decoded = runCatching { Uri.decode(match.groupValues[1]) }.getOrNull()
            if (decoded != null && decoded.contains("<svg", ignoreCase = true)) {
                assets[marker] = decoded
                "\n\n$marker\n\n"
            } else match.value
        }
        return prepared
    }

    private fun appendHtml(source: String, out: MutableList<Block>) {
        val value = source.trim()
        if (value.isEmpty()) return
        val text = value
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""(?i)</p\s*>"""), "\n")
            .replace(Regex("""(?i)<li\b[^>]*>"""), "• ")
            .replace(Regex("""(?s)<!--.*?-->"""), "")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .trim()
        if (text.isNotBlank()) {
            val details = value.contains("<details", ignoreCase = true)
            out += Block(if (details) BlockKind.QUOTE else BlockKind.PARAGRAPH, AnnotatedString(text))
        }
    }

    private fun svgRatio(svg: String): Float {
        val viewBox = Regex("""viewBox=["']\s*[-\d.]+[ ,]+[-\d.]+[ ,]+([\d.]+)[ ,]+([\d.]+)""", RegexOption.IGNORE_CASE)
            .find(svg)
        val width = viewBox?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?: Regex("""width=["']([\d.]+)""").find(svg)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val height = viewBox?.groupValues?.getOrNull(2)?.toFloatOrNull()
            ?: Regex("""height=["']([\d.]+)""").find(svg)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        return if (width != null && height != null && width > 0f && height > 0f) height / width else 0.72f
    }

    private fun inline(parent: Node): AnnotatedString = buildAnnotatedString {
        appendInlineChildren(parent, this)
    }

    private fun appendInlineChildren(parent: Node, out: AnnotatedString.Builder) {
        var child = parent.firstChild
        while (child != null) {
            when (child) {
                is Text -> appendTextWithHighlight(out, child.literal.orEmpty())
                is Code -> {
                    out.pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
                    out.append(child.literal.orEmpty())
                    out.pop()
                }
                is Emphasis -> styled(out, SpanStyle(fontStyle = FontStyle.Italic)) { appendInlineChildren(child, out) }
                is StrongEmphasis -> styled(out, SpanStyle(fontWeight = FontWeight.Bold)) { appendInlineChildren(child, out) }
                is Link -> {
                    val start = out.length
                    out.pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                    appendInlineChildren(child, out)
                    out.pop()
                    if (out.length > start && child.destination.isNotBlank()) {
                        out.addStringAnnotation("URL", child.destination, start, out.length)
                    }
                }
                is Image -> {
                    val alt = plainText(child).ifBlank { child.destination.orEmpty() }
                    out.append("▧ $alt")
                }
                is SoftLineBreak, is HardLineBreak -> out.append('\n')
                is HtmlInline -> out.append(child.literal.orEmpty().replace(Regex("<[^>]*>"), ""))
                else -> when (child.javaClass.simpleName) {
                    "Strikethrough" -> styled(out, SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendInlineChildren(child, out)
                    }
                    else -> if (child.firstChild != null) appendInlineChildren(child, out)
                }
            }
            child = child.next
        }
    }

    private fun appendTextWithHighlight(out: AnnotatedString.Builder, value: String) {
        val matches = Regex("""(?s)==(.+?)==""").findAll(value)
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) out.append(value.substring(cursor, match.range.first))
            out.pushStyle(
                SpanStyle(
                    background = Color(0xFFFFF0A6),
                    color = Color(0xFF3D3200),
                )
            )
            out.append(match.groupValues[1])
            out.pop()
            cursor = match.range.last + 1
        }
        if (cursor < value.length) out.append(value.substring(cursor))
    }

    private inline fun styled(
        out: AnnotatedString.Builder,
        style: SpanStyle,
        body: () -> Unit,
    ) {
        out.pushStyle(style)
        body()
        out.pop()
    }

    private fun plainText(node: Node): String = buildString {
        fun visit(current: Node) {
            when (current) {
                is Text -> append(current.literal.orEmpty())
                is Code -> append(current.literal.orEmpty())
                is HtmlInline -> append(current.literal.orEmpty().replace(Regex("<[^>]*>"), ""))
                is SoftLineBreak, is HardLineBreak -> append(' ')
                else -> {
                    var child = current.firstChild
                    while (child != null) {
                        visit(child)
                        child = child.next
                    }
                }
            }
        }
        visit(node)
    }
}
