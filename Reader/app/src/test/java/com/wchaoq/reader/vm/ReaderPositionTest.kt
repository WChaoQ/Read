package com.wchaoq.reader.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderPositionTest {
    @Test
    fun resolvesFullBookBlockToCorrectChapterAcrossBoundary() {
        val starts = listOf(0, 3, 8)
        val ends = listOf(3, 8, 10)

        val previousTail = resolveChapterReadingPosition(starts, ends, 2)
        val nextHead = resolveChapterReadingPosition(starts, ends, 3)

        assertEquals(0, previousTail?.chapterIndex ?: -1)
        assertEquals(2, previousTail?.localBlockIndex ?: -1)
        assertEquals(1f, previousTail?.chapterRatio ?: -1f, 0.0001f)
        assertEquals(1, nextHead?.chapterIndex ?: -1)
        assertEquals(0, nextHead?.localBlockIndex ?: -1)
        assertEquals(0f, nextHead?.chapterRatio ?: -1f, 0.0001f)
    }

    @Test
    fun rejectsBlocksOutsideChapterRanges() {
        assertNull(resolveChapterReadingPosition(listOf(0, 4), listOf(3, 6), 3))
        assertNull(resolveChapterReadingPosition(listOf(0), listOf(3), -1))
    }

    @Test
    fun mapsPagerCharacterAnchorIntoFlowBlockFraction() {
        assertEquals(0.5f, resolveFlowBlockFraction(50, 100), 0.0001f)
        assertEquals(0.98f, resolveFlowBlockFraction(150, 100), 0.0001f)
        assertEquals(0.25f, resolveFlowBlockFraction(0, 0, 0.25f), 0.0001f)
    }

    @Test
    fun normalizesPersistedPositionValues() {
        val position = ReaderPosition(12, -5, 1.5f).normalized()
        assertEquals(12, position.blockIndex)
        assertEquals(0, position.characterOffset)
        assertEquals(1f, position.blockFraction, 0.0001f)
    }
}
