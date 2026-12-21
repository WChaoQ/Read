package com.wchaoq.reader.ui

import com.wchaoq.reader.ui.reader.shouldPreserveChapterBridge

import org.junit.Assert.assertEquals
import org.junit.Test

class ContinuousChapterTargetTest {
    @Test
    fun firstPositionMapsToFirstContentBlock() {
        assertEquals(0, resolveContinuousTargetBlock(12, 0f))
    }

    @Test
    fun lastPositionMapsToFinalContentBlock() {
        assertEquals(11, resolveContinuousTargetBlock(12, 1f))
    }

    @Test
    fun middlePositionMapsWithinContentBlockRange() {
        assertEquals(6, resolveContinuousTargetBlock(12, 0.55f))
    }

    @Test
    fun emptyAndSingleBlockChaptersRemainSafe() {
        assertEquals(0, resolveContinuousTargetBlock(0, 1f))
        assertEquals(0, resolveContinuousTargetBlock(1, 1f))
    }
    
    @Test
    fun chapterBridgeIsSkippedWhenPreviousChapterDoesNotFillViewport() {
        assertEquals(false, shouldPreserveChapterBridge(720, 1000))
    }

    @Test
    fun chapterBridgeIsKeptWhenPreviousChapterFillsViewport() {
        assertEquals(true, shouldPreserveChapterBridge(999, 1000))
        assertEquals(true, shouldPreserveChapterBridge(1000, 1000))
    }
    
}
