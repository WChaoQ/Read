package com.wchaoq.reader.vm

import com.wchaoq.reader.format.Block
import com.wchaoq.reader.format.BlockKind
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterBlockListTest {
    @Test
    fun fullBookSnapshotProvidesStableGlobalIndicesWithoutLazyChapterLoads() {
        val chapterBlocks = listOf(
            listOf(Block(BlockKind.PARAGRAPH)),
            listOf(Block(BlockKind.HEADING), Block(BlockKind.PARAGRAPH)),
            emptyList(),
            listOf(Block(BlockKind.QUOTE)),
        )
        val document = ReaderDocument(
            blocks = chapterBlocks.flatten(),
            chapterStarts = listOf(0, 1, 3, 3),
            chapterEnds = listOf(1, 3, 3, 4),
        )

        assertEquals(4, document.blocks.size)
        assertEquals(BlockKind.HEADING, document.blocks[1].kind)
        assertEquals(BlockKind.QUOTE, document.blocks[3].kind)
        assertEquals(1, document.chapterIndexForBlock(1))
        assertEquals(3, document.chapterIndexForBlock(3))
        assertEquals(1, document.chapterStart(1))
        assertEquals(3, document.chapterEnd(1))
    }

    @Test
    fun emptyChaptersDoNotShiftFollowingGlobalIndices() {
        val document = ReaderDocument(
            blocks = listOf(Block(BlockKind.PARAGRAPH), Block(BlockKind.HEADING)),
            chapterStarts = listOf(0, 1, 1, 1),
            chapterEnds = listOf(1, 1, 1, 2),
        )

        assertEquals(BlockKind.PARAGRAPH, document.blocks[0].kind)
        assertEquals(BlockKind.HEADING, document.blocks[1].kind)
        assertEquals(3, document.chapterIndexForBlock(1))
    }
}
