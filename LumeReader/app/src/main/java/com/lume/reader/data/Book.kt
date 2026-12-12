package com.lume.reader.data

import kotlinx.serialization.Serializable

enum class BookFormat(val label: String, val ext: String) {
    MD("Markdown", "md"),
    TXT("纯文本", "txt"),
    EPUB("EPUB", "epub"),
    PDF("PDF", "pdf");

    companion object {
        fun of(fileName: String): BookFormat? = when (fileName.substringAfterLast('.', "").lowercase()) {
            "md", "markdown", "mdown", "mkd", "mdx" -> MD
            "txt", "text", "log", "mdtext" -> TXT
            "epub" -> EPUB
            "pdf" -> PDF
            else -> null
        }
    }
}

@Serializable
data class Bookmark(
    val label: String,
    val chapterIndex: Int = 0,
    val progress: Float = 0f,
    val chapterProgress: Float = 0f,
    val createdAt: Long = 0L,
)

@Serializable
data class Book(
    val id: String,
    val fileName: String,
    val title: String,
    val author: String? = null,
    val format: String,
    val sizeBytes: Long = 0L,
    val addedAt: Long = 0L,
    val lastOpenedAt: Long = 0L,
    val progress: Float = 0f,
    val chapterIndex: Int = 0,
    val chapterProgress: Float = 0f,
    /** 页首所在内容块索引；-1 表示尚无锚点（旧数据 / 从未阅读）。 */
    val anchorBlock: Int = -1,
    /** 页首在该块内的字符偏移，与字号、行距、屏幕尺寸无关。 */
    val anchorOffset: Int = 0,
    /** 首个可见项已滚出屏幕的比例（0..1，相对该项自身高度）。 */
    val scrollFraction: Float = 0f,
    val totalChapters: Int = 0,
    val coverFile: String? = null,
    val accentIndex: Int = 0,
    val bookmarks: List<Bookmark> = emptyList(),
    /** 源文件的 SAF uri。书籍内容始终直接打开源文件，不复制、不落盘。 */
    val contentUri: String = "",
) {
    val type: BookFormat get() = runCatching { BookFormat.valueOf(format) }.getOrDefault(BookFormat.TXT)
}

/**
 * 一条目录项。扁平存放，靠 [level] 表达树形层级（先序：父项一定排在其后代之前）。
 * level 只用于比较深浅，起点不要求一致：Markdown 用 1..6、EPUB 目录用 0 起、纯文本用 1/2，
 * 目录面板会换算成相对缩进深度。
 */
data class TocItem(
    val title: String,
    val level: Int,
    val anchor: String,
    val chapterIndex: Int = 0,
    /** 折叠状态的稳定 key；默认取 anchor（EPUB 会显式给每条目录编号，避免同章多小节冲突）。 */
    val id: String = anchor,
    /** EPUB 目录项在章内的 `#` 锚点；非空时点击目录可跳到小节而非章首。 */
    val fragment: String = "",
    /** 「卷 / 部」这类分组节点可能没有自己的正文，仅用于展开子项，点击不跳转。 */
    val navigable: Boolean = true,
)
