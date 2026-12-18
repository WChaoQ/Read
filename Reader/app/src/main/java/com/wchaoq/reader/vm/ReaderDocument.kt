package com.wchaoq.reader.vm

import com.wchaoq.reader.format.Block

/**
 * Immutable coordinate map for the complete EPUB reading stream.
 *
 * Every reader engine addresses content with full-book block indices. Chapter ranges
 * are metadata over that stream, not separate content lists, so crossing a chapter
 * boundary never requires replacing the scroll source or translating engine indices.
 * The document is published as one value to prevent blocks and chapter boundaries
 * from getting out of sync during loading or session teardown.
 */
class ReaderDocument(
    val blocks: List<Block>,
    chapterStarts: List<Int>,
    chapterEnds: List<Int>,
) {
    val chapterStarts: List<Int> = chapterStarts.toList()
    val chapterEnds: List<Int> = chapterEnds.toList()

    init {
        require(this.chapterStarts.size == this.chapterEnds.size) {
            "Chapter start/end arrays must have the same size"
        }
        require(this.chapterStarts.zip(this.chapterEnds).all { (start, end) ->
            start in 0..blocks.size && end in start..blocks.size
        }) {
            "Chapter ranges must be ordered, non-negative, and within the full-book block stream"
        }
        require(this.chapterStarts.zipWithNext().all { (a, b) -> a <= b }) {
            "Chapter starts must be ordered"
        }
    }

    val chapterCount: Int get() = chapterStarts.size

    /** Chapter boundaries used for visual separation in the continuous stream. */
    val chapterStartIndices: Set<Int> = chapterStarts
        .drop(1)
        .filterTo(LinkedHashSet()) { it > 0 && it < blocks.size }

    fun chapterStart(index: Int): Int = chapterStarts.getOrNull(index) ?: 0

    fun chapterEnd(index: Int): Int = chapterEnds.getOrNull(index) ?: blocks.size

    fun chapterIndexForBlock(blockIndex: Int): Int {
        if (blockIndex !in blocks.indices || chapterStarts.isEmpty()) return -1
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
        // Empty spine entries may share the same start as the next real chapter.
        // Walk backwards until a non-empty range actually contains the requested block.
        for (index in candidate downTo 0) {
            if (blockIndex in chapterStarts[index] until chapterEnds[index]) return index
        }
        return -1
    }

    fun chapterRange(index: Int): IntRange {
        val start = chapterStart(index)
        val end = chapterEnd(index)
        return start until end
    }

    companion object {
        val Empty = ReaderDocument(emptyList(), emptyList(), emptyList())
    }
}
