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

/**
 * Resolve a global block index to the chapter whose start offset is the greatest
 * value not exceeding it. Repeated offsets intentionally select the last chapter
 * at that boundary; callers that need to skip empty chapters should use
 * ReaderDocument.chapterIndexForBlock, which also checks chapter end offsets.
 */
internal fun resolveChapterIndexForBlock(
    chapterStarts: List<Int>,
    blockIndex: Int,
): Int {
    if (chapterStarts.isEmpty() || blockIndex < 0) return -1
    var low = 0
    var high = chapterStarts.lastIndex
    var candidate = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (chapterStarts[mid] <= blockIndex) {
            candidate = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return candidate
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
    var low = 0
    var high = chapterStarts.lastIndex
    var candidate = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (chapterStarts[mid] <= blockIndex) {
            candidate = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    // Skip empty spine entries that share a boundary with the following chapter.
    val chapter = (candidate downTo 0).firstOrNull { blockIndex in chapterStarts[it] until chapterEnds[it] }
        ?: return null
    val start = chapterStarts[chapter]
    val end = chapterEnds[chapter]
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
