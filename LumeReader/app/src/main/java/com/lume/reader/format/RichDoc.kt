package com.lume.reader.format

import androidx.compose.ui.text.AnnotatedString
import com.lume.reader.data.TocItem

/**
 * 原生排版的文档模型：解析阶段一次性产出结构化块，渲染阶段只做「块 -> 文本」的布局，
 * 不再生成 HTML、不经过 WebView。
 */
enum class BlockKind { HEADING, PARAGRAPH, QUOTE, CODE, LIST, RULE, IMAGE, TABLE }

data class Block(
    val kind: BlockKind,
    val text: AnnotatedString = AnnotatedString(""),
    /** 标题级别 1..6；列表缩进层级 0.. */
    val level: Int = 0,
    /** 列表符号，如「•」「1.」 */
    val marker: String? = null,
    /** 目录锚点：Markdown 标题序号，或 EPUB 正文中元素 id（用于 #fragment 定位） */
    val anchor: String? = null,
    /** EPUB 内图片路径（zip 相对路径） */
    val imagePath: String? = null,
    /** 图片高宽比，用于占位与分页预留 */
    val imageRatio: Float = 0.66f,
    /** 表格内容，第一行为表头 */
    val rows: List<List<String>> = emptyList(),
    val codeLang: String? = null,
    /** Inline SVG source rendered locally through AndroidSVG. */
    val rawContent: String? = null,
)

data class RichDoc(
    val blocks: List<Block> = emptyList(),
    val toc: List<TocItem> = emptyList(),
    val title: String? = null,
    val words: Int = 0,
    /** 原始 Markdown：供完整 HTML/SVG 渲染器使用；非 Markdown 文档为空。 */
    val rawMarkdown: String? = null,
) {
    val isEmpty: Boolean get() = blocks.isEmpty()
}
