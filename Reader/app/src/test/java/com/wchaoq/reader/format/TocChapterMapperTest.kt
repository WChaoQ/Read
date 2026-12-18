package com.wchaoq.reader.format

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class TocChapterMapperTest {

    @Test
    fun `group nodes inherit first navigable descendant without crossing sibling boundary`() {
        val entries = listOf(
            TocEntry("Part One", 0, "", ""),
            TocEntry("Chapter One", 1, "c1.xhtml", ""),
            TocEntry("Section", 2, "c1.xhtml", "s1"),
            TocEntry("Chapter Two", 1, "c2.xhtml", ""),
            TocEntry("Part Two", 0, "", ""),
            TocEntry("Chapter Three", 1, "c3.xhtml", ""),
        )

        assertArrayEquals(
            intArrayOf(0, 0, 0, 1, 2, 2),
            mapTocEntriesToChapterIndices(
                entries,
                mapOf("c1.xhtml" to 0, "c2.xhtml" to 1, "c3.xhtml" to 2),
            ),
        )
    }

    @Test
    fun `unmatched group uses first descendant with a spine match`() {
        val entries = listOf(
            TocEntry("Part", 0, "", ""),
            TocEntry("External", 1, "external.xhtml", ""),
            TocEntry("Chapter", 1, "chapter.xhtml", ""),
            TocEntry("No target", 0, "", ""),
        )

        assertArrayEquals(
            intArrayOf(4, -1, 4, -1),
            mapTocEntriesToChapterIndices(entries, mapOf("chapter.xhtml" to 4)),
        )
    }

    @Test
    fun `direct spine match takes precedence over child chapter`() {
        val entries = listOf(
            TocEntry("Parent", 0, "parent.xhtml", ""),
            TocEntry("Child", 1, "child.xhtml", ""),
        )

        assertArrayEquals(
            intArrayOf(7, 8),
            mapTocEntriesToChapterIndices(entries, mapOf("parent.xhtml" to 7, "child.xhtml" to 8)),
        )
    }
}
