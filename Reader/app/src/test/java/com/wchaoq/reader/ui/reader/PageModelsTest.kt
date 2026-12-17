package com.wchaoq.reader.ui.reader

import com.wchaoq.reader.data.Book
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.roundToInt

class PageModelsTest {

    @Test
    fun `anchor resolves to the page containing the exact character offset`() {
        val pages = listOf(
            Page(listOf(Slice(0, 0, 100))),
            Page(listOf(Slice(0, 100, 200))),
            Page(listOf(Slice(0, 200, 300), Slice(1))),
        )
        assertEquals(0, findPageByAnchor(pages, 0, 0))
        assertEquals(0, findPageByAnchor(pages, 0, 99))
        assertEquals(1, findPageByAnchor(pages, 0, 100))
        assertEquals(1, findPageByAnchor(pages, 0, 199))
        assertEquals(2, findPageByAnchor(pages, 0, 200))
        assertEquals(2, findPageByAnchor(pages, 1, 0))
    }

    @Test
    fun `whole-block slice only matches at offset zero`() {
        val pages = listOf(
            Page(listOf(Slice(3))),
            Page(listOf(Slice(3, 0, 10))),
        )
        assertEquals(0, findPageByAnchor(pages, 3, 0))
        assertEquals(1, findPageByAnchor(pages, 3, 5))
    }

    @Test
    fun `ratio restore drifts after repagination while anchor stays on the same line`() {
        // 旧排版 5 页，停在第 3 页；新排版因字号变化只剩 3 页。
        val before = (0 until 5).map { i -> Page(listOf(Slice(0, i * 100, (i + 1) * 100))) }
        val after = listOf(
            Page(listOf(Slice(0, 0, 167))),
            Page(listOf(Slice(0, 167, 334))),
            Page(listOf(Slice(0, 334, 500))),
        )
        val savedPage = 3
        val savedOffset = savedPage * 100

        val byRatio = (savedPage.toFloat() / (before.size - 1) * (after.size - 1)).roundToInt()
        val byAnchor = findPageByAnchor(after, 0, savedOffset)

        assertEquals(3, findPageByAnchor(before, 0, savedOffset))
        assertEquals(2, byRatio)   // 比例反算偏了一页
        assertEquals(1, byAnchor) // 锚点仍指向原来的那一行
        assertNotEquals(byRatio, byAnchor)
    }

    @Test
    fun `invalid anchor is reported or falls back to first page of the block`() {
        val pages = listOf(Page(listOf(Slice(0, 0, 50))))
        assertEquals(-1, findPageByAnchor(pages, -1, 0))
        assertEquals(-1, findPageByAnchor(pages, 99, 0))
        // 书籍被编辑导致字符偏移越界时，退回到该块首次出现的页，而不是乱跳
        assertEquals(0, findPageByAnchor(pages, 0, 999))
        assertEquals(-1, findPageByAnchor(emptyList(), 0, 0))
    }

    @Test
    fun `relayout keeps intra-page fraction instead of snapping back to page top`() {
        // 字号调大后页数由 5 变 3；旧实现把页内比例清零，用户被甩回页首。
        val before = (0 until 5).map { i -> Page(listOf(Slice(0, i * 100, (i + 1) * 100))) }
        val after = listOf(
            Page(listOf(Slice(0, 0, 167))),
            Page(listOf(Slice(0, 167, 334))),
            Page(listOf(Slice(0, 334, 500))),
        )
        val savedPage = 3
        val savedOffset = savedPage * 100
        val fraction = 0.62f

        val relocated = relocateOnRelayout(after, 0, savedOffset, fraction)

        assertEquals(3, findPageByAnchor(before, 0, savedOffset))
        assertEquals(1, relocated?.first)              // 锚点落在新排版的第 2 页
        assertEquals(fraction, relocated?.second ?: -1f, 0f) // 页内比例原样保留
        assertNotEquals(savedPage, relocated?.first)
    }

    @Test
    fun `relayout never targets a page that does not contain the anchor`() {
        val pages = listOf(
            Page(listOf(Slice(0, 0, 120))),
            Page(listOf(Slice(0, 120, 240))),
            Page(listOf(Slice(0, 240, 360), Slice(1))),
        )
        for (offset in listOf(0, 119, 120, 239, 240, 359)) {
            val target = relocateOnRelayout(pages, 0, offset, 0.4f)?.first
                ?: error("anchor $offset should resolve")
            val hit = pages[target].slices.any { s ->
                s.blockIndex == 0 && (s.end == 0 || (offset >= s.start && offset < s.end))
            }
            org.junit.Assert.assertTrue("anchor $offset landed on wrong page", hit)
        }
    }

    @Test
    fun `relayout returns null for invalid anchors and clamps fraction`() {
        assertNull(relocateOnRelayout(emptyList(), 0, 10, 0.5f))
        assertNull(relocateOnRelayout(listOf(Page(listOf(Slice(0, 0, 50)))), -1, 0, 0.5f))
        assertNull(relocateOnRelayout(listOf(Page(listOf(Slice(0, 0, 50)))), 9, 0, 0.5f))

        val pages = listOf(Page(listOf(Slice(0, 0, 50))))
        assertEquals(0f, relocateOnRelayout(pages, 0, 10, -0.3f)?.second ?: -1f, 0f)
        assertEquals(1f, relocateOnRelayout(pages, 0, 10, 1.8f)?.second ?: -1f, 0f)
    }

    @Test
    fun `legacy book json without new fields keeps safe defaults`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = """{"id":"a","fileName":"b.txt","title":"B","format":"TXT","progress":0.5,"contentUri":"content://x"}"""
        val book = json.decodeFromString(Book.serializer(), legacy)
        assertEquals(-1, book.anchorBlock)
        assertEquals(0, book.anchorOffset)
        assertEquals(0f, book.scrollFraction, 0f)
        assertEquals(0.5f, book.progress, 0f)
    }
}
