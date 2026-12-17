package com.wchaoq.reader.ui.sheets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TocTreeTest {

    @Test
    fun `layout maps nested levels to parents and continuous depth`() {
        val l = TocTree.layout(listOf(0, 1, 2, 1, 0))
        assertEquals(listOf(-1, 0, 1, 0, -1), l.parent.toList())
        assertEquals(listOf(0, 1, 2, 1, 0), l.depth.toList())
        assertEquals(listOf(true, true, false, false, false), l.hasChildren.toList())
    }

    @Test
    fun `level jumps still attach to nearest shallower item`() {
        // Markdown 常见：# 一级 -> ### 三级 -> ## 二级 -> # 一级
        val l = TocTree.layout(listOf(1, 3, 2, 1))
        assertEquals(listOf(-1, 0, 0, -1), l.parent.toList())
        assertEquals(listOf(0, 1, 1, 0), l.depth.toList())
        assertTrue(l.hasChildren[0])
    }

    @Test
    fun `flat list has no parents and all items visible`() {
        val l = TocTree.layout(listOf(0, 0, 0))
        assertEquals(listOf(-1, -1, -1), l.parent.toList())
        assertEquals(listOf(0, 0, 0), l.depth.toList())
        assertEquals(listOf(0, 1, 2), TocTree.visible(l, emptySet(), listOf("a", "b", "c")))
    }

    @Test
    fun `collapsing a parent hides descendants but keeps siblings visible`() {
        val l = TocTree.layout(listOf(0, 1, 2, 0, 1))
        val ids = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf(0, 1, 2, 3, 4), TocTree.visible(l, emptySet(), ids))
        assertEquals(listOf(0, 1, 3, 4), TocTree.visible(l, setOf("b"), ids))
        assertEquals(listOf(0, 3, 4), TocTree.visible(l, setOf("a"), ids))
        assertEquals(listOf(0, 3), TocTree.visible(l, setOf("a", "d"), ids))
    }

    @Test
    fun `collapsed leaf has no effect`() {
        val l = TocTree.layout(listOf(0, 1, 1))
        val ids = listOf("a", "b", "c")
        assertEquals(listOf(0, 1, 2), TocTree.visible(l, setOf("c"), ids))
    }

    @Test
    fun `ancestorIds walks from parent to root`() {
        val l = TocTree.layout(listOf(0, 1, 2, 1, 0))
        val ids = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("b", "a"), TocTree.ancestorIds(l, 2, ids))
        assertEquals(listOf("a"), TocTree.ancestorIds(l, 3, ids))
        assertTrue(TocTree.ancestorIds(l, 0, ids).isEmpty())
        assertTrue(TocTree.ancestorIds(l, 99, ids).isEmpty())
    }

    @Test
    fun `empty toc is safe`() {
        val l = TocTree.layout(emptyList())
        assertTrue(l.parent.isEmpty())
        assertTrue(TocTree.visible(l, setOf("x"), emptyList()).isEmpty())
    }
}
