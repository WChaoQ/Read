package com.wchaoq.reader.vm

import com.wchaoq.reader.format.Block

/**
 * Lightweight full-book index. The list facade keeps global block coordinates stable,
 * while chapter bodies are resolved through a bounded chapter cache on demand.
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

    companion object {
        val Empty = ReaderDocument(emptyList(), emptyList(), emptyList())
    }
}

/**
 * Random-access full-book block coordinates backed by chapter-sized values.
 * Only the provider's bounded cache owns parsed chapter blocks; this list stores
 * chapter counts and prefix offsets, never a second all-book Block reference array.
 */
internal class ChapterBlockList(
    private val chapterCounts: List<Int>,
    private val loadChapter: (Int) -> List<Block>,
) : AbstractList<Block>() {
    private val starts = IntArray(chapterCounts.size + 1).also { offsets ->
        chapterCounts.forEachIndexed { index, count ->
            require(count >= 0)
            offsets[index + 1] = offsets[index] + count
        }
    }

    override val size: Int get() = starts.lastOrNull() ?: 0

    override fun get(index: Int): Block {
        if (index !in 0 until size) throw IndexOutOfBoundsException("block=$index size=$size")
        var low = 0
        var high = chapterCounts.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            when {
                index < starts[mid] -> high = mid - 1
                index >= starts[mid + 1] -> low = mid + 1
                else -> return loadChapter(mid).getOrElse(index - starts[mid]) {
                    throw IndexOutOfBoundsException("Chapter $mid changed while reading block $index")
                }
            }
        }
        throw IndexOutOfBoundsException("No chapter for block $index")
    }
}
