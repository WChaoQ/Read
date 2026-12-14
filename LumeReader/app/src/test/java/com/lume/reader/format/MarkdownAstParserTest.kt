package com.lume.reader.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAstParserTest {
    @Test
    fun parsesGfmTableAndStrikethrough() {
        val doc = MarkdownAstParser.parse("| Name | Value |\n| --- | --- |\n| **A** | ~~old~~ |")
        assertTrue(doc.blocks.any { it.kind == BlockKind.TABLE })
        assertTrue(doc.blocks.any { it.kind == BlockKind.TABLE && it.rows.flatten().contains("old") })
    }

    @Test
    fun parsesTaskLists() {
        val doc = MarkdownAstParser.parse("- [x] finished\n- [ ] pending")
        val tasks = doc.blocks.filter { it.kind == BlockKind.LIST }
        assertEquals(2, tasks.size)
        assertEquals("☑", tasks[0].marker)
        assertEquals("☐", tasks[1].marker)
    }

    @Test
    fun ignoresRawHtmlInsteadOfConvertingItToText() {
        val doc = MarkdownAstParser.parse("<div>not rendered</div>\n\nvisible Markdown")
        assertFalse(doc.blocks.any { it.text.text.contains("not rendered") })
        assertTrue(doc.blocks.any { it.text.text.contains("visible Markdown") })
    }

    @Test
    fun extractsInlineSvgAsNativeImageBlock() {
        val svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>"
        val doc = MarkdownAstParser.parse(svg)
        val image = doc.blocks.firstOrNull { it.kind == BlockKind.IMAGE }
        assertNotNull(image)
        assertTrue(image?.rawContent?.contains("<svg") == true)
    }

    @Test
    fun parsesDisplayMathAsItsOwnBlock() {
        val doc = MarkdownAstParser.parse("\$\$\\frac{a}{b}\$\$")
        assertTrue(doc.blocks.any { it.kind == BlockKind.MATH && it.text.text.contains("⁄") })
    }
}
