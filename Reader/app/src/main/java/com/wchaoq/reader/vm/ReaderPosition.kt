package com.wchaoq.reader.vm

/**
 * Layout-independent reading position shared by the flow and pager engines.
 * blockIndex uses full-book coordinates; characterOffset identifies text inside
 * the block, while blockFraction is a fallback for non-text blocks and reflow.
 */
data class ReaderPosition(
    val blockIndex: Int = -1,
    val characterOffset: Int = 0,
    val blockFraction: Float = 0f,
) {
    fun normalized(): ReaderPosition = copy(
        characterOffset = characterOffset.coerceAtLeast(0),
        blockFraction = blockFraction.coerceIn(0f, 1f),
    )
}

internal data class ChapterReadingPosition(
    val chapterIndex: Int,
    val localBlockIndex: Int,
    val chapterBlockCount: Int,
    val chapterRatio: Float,
)

internal fun resolveChapterReadingPosition(
    chapterStarts: List<Int>,
    chapterEnds: List<Int>,
    blockIndex: Int,
): ChapterReadingPosition? {
    if (chapterStarts.isEmpty() || chapterStarts.size != chapterEnds.size || blockIndex < 0) return null
    val chapter = chapterStarts.indexOfLast { it <= blockIndex }
    if (chapter !in chapterStarts.indices) return null
    val start = chapterStarts[chapter]
    val end = chapterEnds[chapter]
    if (blockIndex !in start until end) return null
    val count = (end - start).coerceAtLeast(1)
    val local = (blockIndex - start).coerceIn(0, count - 1)
    val ratio = if (count <= 1) 0f else local.toFloat() / (count - 1)
    return ChapterReadingPosition(chapter, local, count, ratio)
}

/**
 * Maps a character anchor to a normalized flow-item offset. This is an estimate:
 * actual glyph-to-pixel mapping depends on line wrapping and is refined by layout sampling.
 */
internal fun resolveFlowBlockFraction(
    characterOffset: Int,
    textLength: Int,
    fallbackFraction: Float = 0f,
): Float = if (textLength > 0) {
    (characterOffset.toFloat() / textLength).coerceIn(0f, 0.98f)
} else {
    fallbackFraction.coerceIn(0f, 0.98f)
}
