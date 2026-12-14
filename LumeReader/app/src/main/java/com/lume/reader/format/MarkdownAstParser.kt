package com.lume.reader.format

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.sp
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
import java.util.Base64

/**
 * Native CommonMark/GFM AST conversion.
 * HTML containers are stripped while their textual/Markdown contents are kept.
 * Fenced code and inline code are protected from HTML/SVG preprocessing.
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
        val prepared = prepareSource(normalized, svgAssets)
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

    private fun prepareSource(source: String, assets: MutableMap<String, String>): String {
        val output = StringBuilder()
        val outside = StringBuilder()
        var fenceChar: Char? = null
        var fenceLength = 0
        fun flushOutside() {
            if (outside.isNotEmpty()) {
                output.append(preprocessOutside(outside.toString(), assets))
                outside.setLength(0)
            }
        }
        val lines = source.split('\n')
        for ((index, line) in lines.withIndex()) {
            val opening = Regex("""^ {0,3}(\x60{3,}|~{3,})""").find(line)
            val wasFenceLine = fenceChar != null || opening != null
            if (fenceChar == null && opening != null) {
                flushOutside()
                val run = opening.groupValues[1]
                fenceChar = run.first()
                fenceLength = run.length
                output.append(line)
            } else if (fenceChar != null) {
                output.append(line)
                val close = Regex("""^ {0,3}([\x60~]+)[ \t]*$""").find(line)
                if (close != null && close.groupValues[1].all { it == fenceChar } &&
                    close.groupValues[1].length >= fenceLength
                ) {
                    fenceChar = null
                    fenceLength = 0
                }
            } else {
                outside.append(line)
            }
            if (index != lines.lastIndex) {
                if (wasFenceLine) output.append('\n') else outside.append('\n')
            }
        }
        flushOutside()
        return output.toString()
    }

    private fun preprocessOutside(source: String, assets: MutableMap<String, String>): String {
        var value = Regex("""(?s)<!--.*?-->""").replace(source, "")
        val inlineCode = mutableListOf<String>()
        value = Regex("""(?s)(\x60+)(.+?)\1""").replace(value) { match ->
            val token = "LUME_INLINE_CODE_${inlineCode.size}"
            inlineCode += match.value
            token
        }
        // Protect TeX regions before CommonMark can consume escaped delimiters
        // such as \(, \), \[ and \]. Inline/fenced code has already been protected.
        value = Regex("""(?s)\$\$(.+?)\$\$""").replace(value) { encodeMathToken(it.value) }
        value = Regex("""(?s)\\\[(.+?)\\\]""").replace(value) { encodeMathToken(it.value) }
        value = Regex("""(?s)\\\((.+?)\\\)""").replace(value) { encodeMathToken(it.value) }
        value = Regex("""(?s)(?<!\\)\$(?!\$)(.+?)(?<!\\)\$""").replace(value) { encodeMathToken(it.value) }
        value = Regex("""(?is)<svg\b.*?</svg\s*>""").replace(value) { match ->
            val token = "LUME_NATIVE_SVG_${assets.size}"
            assets[token] = match.value
            "\n\n$token\n\n"
        }
        value = Regex("""(?i)<br\s*/?>""").replace(value, "\n")
        value = Regex("""</?[A-Za-z][A-Za-z0-9:-]*(?:\s+[^<>]*?)?\s*/?>""").replace(value, "")
        inlineCode.forEachIndexed { index, code -> value = value.replace("LUME_INLINE_CODE_$index", code) }
        return value
    }

    private fun appendBlocks(
        parent: Node,
        out: MutableList<Block>,
        toc: MutableList<TocItem>,
        svgAssets: Map<String, String>,
        nextHeading: () -> Int,
        quote: Boolean = false,
        level: Int = 0,
    ) {
        var node = parent.firstChild
        while (node != null) {
            appendNode(node, out, toc, svgAssets, nextHeading, quote, level)
            node = node.next
        }
    }

    private fun appendNode(
        node: Node,
        out: MutableList<Block>,
        toc: MutableList<TocItem>,
        svgAssets: Map<String, String>,
        nextHeading: () -> Int,
        quote: Boolean,
        level: Int,
    ) {
        when (node) {
            is Heading -> {
                val text = inline(node)
                val title = text.text.trim()
                if (title.isNotEmpty()) {
                    val sequence = nextHeading()
                    val anchor = "h${sequence}"
                    out += Block(BlockKind.HEADING, text, level = node.level, anchor = anchor)
                    toc += TocItem(title = title, level = node.level, anchor = anchor)
                }
            }
            is Paragraph -> appendParagraph(node, out, svgAssets, quote, level)
            is FencedCodeBlock -> appendCode(node.info, node.literal, out)
            is IndentedCodeBlock -> out += Block(BlockKind.CODE, AnnotatedString(node.literal.orEmpty().trimEnd()), level = level)
            is BlockQuote -> appendBlocks(node, out, toc, svgAssets, nextHeading, quote = true, level = level)
            is ThematicBreak -> out += Block(BlockKind.RULE)
            is HtmlBlock -> if (node.firstChild != null) appendBlocks(node, out, toc, svgAssets, nextHeading, quote, level)
            else -> when (node.javaClass.simpleName) {
                "BulletList", "OrderedList" -> appendList(node, out, toc, svgAssets, nextHeading, level)
                "TableBlock" -> appendTable(node, out)
                "FootnoteDefinition" -> {
                    val value = restoreMathTokens(plainText(node)).trim()
                    if (value.isNotEmpty()) out += Block(BlockKind.QUOTE, AnnotatedString(value), level = level)
                }
                else -> if (node.firstChild != null) appendBlocks(node, out, toc, svgAssets, nextHeading, quote, level)
            }
        }
    }

    private fun appendParagraph(
        paragraph: Paragraph,
        out: MutableList<Block>,
        svgAssets: Map<String, String>,
        quote: Boolean,
        level: Int,
    ) {
        val plain = restoreMathTokens(plainText(paragraph)).trim()
        MathParser.extractDisplay(plain)?.let {
            out += Block(BlockKind.MATH, AnnotatedString(MathParser.render(it)), level = level)
            return
        }
        var text = AnnotatedString.Builder()
        fun flushText() {
            val annotated = text.toAnnotatedString()
            if (annotated.length > 0) {
                out += Block(if (quote) BlockKind.QUOTE else BlockKind.PARAGRAPH, annotated, level = level)
            }
            text = AnnotatedString.Builder()
        }
        var child = paragraph.firstChild
        while (child != null) {
            when (child) {
                is Text -> {
                    val svg = svgAssets[child.literal.orEmpty().trim()]
                    if (svg != null) {
                        flushText()
                        out += Block(BlockKind.IMAGE, rawContent = svg, imageRatio = svgRatio(svg), level = level)
                    } else appendInlineNode(child, text)
                }
                is Image -> {
                    flushText()
                    out += Block(BlockKind.IMAGE, AnnotatedString(plainText(child).trim()), imagePath = child.destination, imageRatio = 0.72f, level = level)
                }
                else -> appendInlineNode(child, text)
            }
            child = child.next
        }
        flushText()
    }

    private fun appendCode(info: String?, literal: String?, out: MutableList<Block>) {
        val lang = info?.trim()?.substringBefore(' ')?.lowercase()?.takeIf { it.isNotBlank() }
        val body = literal.orEmpty().trimEnd()
        when (lang) {
            "math", "latex", "tex" -> out += Block(BlockKind.MATH, AnnotatedString(MathParser.render(body)))
            "svg" -> out += Block(BlockKind.IMAGE, rawContent = body, imageRatio = svgRatio(body))
            else -> out += Block(BlockKind.CODE, AnnotatedString(body), codeLang = lang)
        }
    }

    private fun appendList(
        list: Node,
        out: MutableList<Block>,
        toc: MutableList<TocItem>,
        svgAssets: Map<String, String>,
        nextHeading: () -> Int,
        level: Int,
    ) {
        val ordered = list.javaClass.simpleName == "OrderedList"
        val start = runCatching { list.javaClass.getMethod("getStartNumber").invoke(list) as? Int ?: 1 }.getOrDefault(1)
        var number = start
        var item = list.firstChild
        while (item != null) {
            if (item.javaClass.simpleName == "ListItem") {
                val firstParagraph = generateSequence(item.firstChild) { it.next }.firstOrNull { it is Paragraph }
                val taskMarker = firstParagraph?.let(::findTaskMarker)
                val task = taskMarker?.let { marker ->
                    val checked = runCatching { marker.javaClass.getMethod("isChecked").invoke(marker) as? Boolean }.getOrNull() == true
                    if (checked) "☑" else "☐"
                }
                if (firstParagraph != null) {
                    val marker = task ?: if (ordered) "$number." else "•"
                    out += Block(BlockKind.LIST, inline(firstParagraph), level = level, marker = marker)
                }
                number++
                var child = item.firstChild
                var skippedFirstParagraph = false
                while (child != null) {
                    if (child === firstParagraph && !skippedFirstParagraph) {
                        skippedFirstParagraph = true
                    } else {
                        appendNode(child, out, toc, svgAssets, nextHeading, child is BlockQuote, level + 1)
                    }
                    child = child.next
                }
            }
            item = item.next
        }
    }

    private fun findTaskMarker(parent: Node): Node? {
        var child = parent.firstChild
        while (child != null) {
            if (child.javaClass.simpleName == "TaskListItemMarker") return child
            findTaskMarker(child)?.let { return it }
            child = child.next
        }
        return null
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
                        if (cell.javaClass.simpleName == "TableCell") cells += inline(cell).text.trim()
                        cell = cell.next
                    }
                    rows += cells
                } else if (row.firstChild != null) collectRows(row)
                row = row.next
            }
        }
        collectRows(table)
        if (rows.isNotEmpty()) {
            val width = rows.maxOf { it.size }
            out += Block(BlockKind.TABLE, rows = rows.map { row -> List(width) { row.getOrElse(it) { "" } } })
        }
    }

    private fun encodeMathToken(source: String): String {
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(source.toByteArray(Charsets.UTF_8))
        return "LUME_MATH_" + encoded + "_END"
    }

    private fun restoreMathTokens(source: String): String =
        Regex("""LUME_MATH_([A-Za-z0-9_-]+)_END""").replace(source) { match ->
            runCatching {
                String(Base64.getUrlDecoder().decode(match.groupValues[1]), Charsets.UTF_8)
            }.getOrDefault(match.value)
        }

    private fun svgRatio(svg: String): Float {
        val viewBox = Regex("""viewBox=["']\s*[-\d.]+[ ,]+[-\d.]+[ ,]+([\d.]+)[ ,]+([\d.]+)""", RegexOption.IGNORE_CASE).find(svg)
        val width = viewBox?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: Regex("""width=["']([\d.]+)""").find(svg)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val height = viewBox?.groupValues?.getOrNull(2)?.toFloatOrNull() ?: Regex("""height=["']([\d.]+)""").find(svg)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        return if (width != null && height != null && width > 0f && height > 0f) (height / width).coerceIn(0.08f, 4f) else 0.72f
    }

    private fun inline(parent: Node): AnnotatedString = buildAnnotatedString { appendInlineChildren(parent, this) }

    private fun appendInlineChildren(parent: Node, out: AnnotatedString.Builder) {
        var child = parent.firstChild
        while (child != null) {
            appendInlineNode(child, out)
            child = child.next
        }
    }

    private fun appendInlineNode(node: Node, out: AnnotatedString.Builder) {
        when (node) {
            is Text -> appendTextWithHighlight(out, MathParser.renderInline(restoreMathTokens(node.literal.orEmpty())))
            is Code -> {
                out.pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
                out.append(node.literal.orEmpty())
                out.pop()
            }
            is Emphasis -> styled(out, SpanStyle(fontStyle = FontStyle.Italic)) { appendInlineChildren(node, out) }
            is StrongEmphasis -> styled(out, SpanStyle(fontWeight = FontWeight.Bold)) { appendInlineChildren(node, out) }
            is Link -> {
                val start = out.length
                out.pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                appendInlineChildren(node, out)
                out.pop()
                if (out.length > start && node.destination.isNotBlank()) out.addStringAnnotation("url", node.destination, start, out.length)
            }
            is Image -> out.append(plainText(node).ifBlank { node.destination.orEmpty() })
            is SoftLineBreak, is HardLineBreak -> out.append('\n')
            is HtmlInline -> Unit
            else -> when (node.javaClass.simpleName) {
                "Strikethrough" -> styled(out, SpanStyle(textDecoration = TextDecoration.LineThrough)) { appendInlineChildren(node, out) }
                "TaskListItemMarker" -> Unit
                "FootnoteReference" -> {
                    val label = runCatching { node.javaClass.getMethod("getLabel").invoke(node)?.toString() }.getOrNull().orEmpty()
                    out.pushStyle(SpanStyle(fontSize = 0.72f.sp, baselineShift = BaselineShift.Superscript))
                    out.append("[$label]")
                    out.pop()
                }
                else -> if (node.firstChild != null) appendInlineChildren(node, out)
            }
        }
    }

    private fun appendTextWithHighlight(out: AnnotatedString.Builder, value: String) {
        val matches = Regex("""(?s)==(.+?)==""").findAll(value)
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) out.append(value.substring(cursor, match.range.first))
            out.pushStyle(SpanStyle(background = Color(0xFFFFF0A6), color = Color(0xFF3D3200)))
            out.append(match.groupValues[1])
            out.pop()
            cursor = match.range.last + 1
        }
        if (cursor < value.length) out.append(value.substring(cursor))
    }

    private inline fun styled(out: AnnotatedString.Builder, style: SpanStyle, body: () -> Unit) {
        out.pushStyle(style)
        body()
        out.pop()
    }

    private fun plainText(node: Node): String = buildString {
        fun visit(current: Node) {
            when (current) {
                is Text -> append(current.literal.orEmpty())
                is Code -> append(current.literal.orEmpty())
                is HtmlInline -> Unit
                is SoftLineBreak, is HardLineBreak -> append('\n')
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