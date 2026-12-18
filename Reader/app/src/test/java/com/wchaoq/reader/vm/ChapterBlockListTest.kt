package com.wchaoq.reader.vm

import com.wchaoq.reader.format.Block
import com.wchaoq.reader.format.BlockKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterBlockListTest {
    @Test
    fun resolvesGlobalIndicesWithoutEagerlyLoadingChapters() {
        val loads = mutableListOf<Int>()
        val chapters = listOf(
            listOf(Block(BlockKind.PARAGRAPH)),
            listOf(Block(BlockKind.HEADING), Block(BlockKind.PARAGRAPH)),
            emptyList(),
            listOf(Block(BlockKind.QUOTE)),
        )
        val blocks = ChapterBlockList(chapters.map { it.size }) { chapter ->
            loads += chapter
            chapters[chapter]
        }

        assertEquals(4, blocks.size)
        assertTrue(loads.isEmpty())
        assertEquals(BlockKind.HEADING, blocks[1].kind)
        assertEquals(listOf(1), loads)
        assertEquals(BlockKind.QUOTE, blocks[3].kind)
        assertEquals(listOf(1, 3), loads)
    }

    @Test
    fun handlesEmptyChaptersAtGlobalBoundaries() {
        val blocks = ChapterBlockList(listOf(1, 0, 0, 1)) { chapter ->
            when (chapter) {
                0 -> listOf(Block(BlockKind.PARAGRAPH))
                3 -> listOf(Block(BlockKind.HEADING))
                else -> emptyList()
            }
        }

        assertEquals(2, blocks.size)
        assertEquals(BlockKind.PARAGRAPH, blocks[0].kind)
        assertEquals(BlockKind.HEADING, blocks[1].kind)
    }
}
