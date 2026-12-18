package com.wchaoq.reader.vm

import com.wchaoq.reader.format.Block

/**
 * Full-book in-memory snapshot. Blocks are parsed off the UI thread before publication,
 * and all random access is side-effect-free with stable global coordinates.
 */
class ReaderDocument(
    blocks: List<Block>,
    chapterStarts: List<Int>,
    chapterEnds: List<Int>,
) {
    val blocks: List<Block> = if (blocks is AnchorIndexedBlocks) blocks else AnchorIndexedBlocksImpl(blocks)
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
            } else high = mid - 1
        }
        for (index in candidate downTo 0) {
            if (blockIndex in chapterStarts[index] until chapterEnds[index]) return index
        }
        return -1
    }

    fun chapterRange(index: Int): IntRange = chapterStart(index) until chapterEnd(index)

    fun indexOfAnchor(anchor: String, start: Int = 0, end: Int = blocks.size): Int {
        val indexed = blocks as? AnchorIndexedBlocks ?: return -1
        return indexed.indexOfAnchor(anchor, start, end)
    }

    companion object {
        val Empty = ReaderDocument(emptyList(), emptyList(), emptyList())
    }
}

/** Immutable block list with a prebuilt anchor index; lookup never scans the book on UI. */
internal interface AnchorIndexedBlocks : List<Block> {
    fun indexOfAnchor(anchor: String, start: Int = 0, end: Int = size): Int
}

private class AnchorIndexedBlocksImpl(
    private val source: List<Block>,
) : AbstractList<Block>(), AnchorIndexedBlocks {
    // EPUB fragment IDs are chapter-scoped in practice and may repeat across chapters.
    // Retain every occurrence so a chapter-local lookup resolves the right copy.
    private val anchorToIndices: Map<String, List<Int>> = buildMap<String, MutableList<Int>> {
        source.forEachIndexed { index, block ->
            val anchor = block.anchor
            if (!anchor.isNullOrBlank()) getOrPut(anchor) { mutableListOf() }.add(index)
        }
    }.mapValues { (_, indices) -> indices.toList() }

    override val size: Int get() = source.size
    override fun get(index: Int): Block = source[index]
    override fun indexOfAnchor(anchor: String, start: Int, end: Int): Int {
        val indices = anchorToIndices[anchor] ?: return -1
        val insertion = indices.binarySearch(start).let { if (it >= 0) it else -it - 1 }
        return indices.getOrNull(insertion)?.takeIf { it < end } ?: -1
    }
}
