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
    fun stripsHtmlTagsButKeepsTheirTextAndFollowingMarkdown() {
        val doc = MarkdownAstParser.parse("<div>visible inside wrapper</div>\n\nvisible Markdown")
        assertTrue(doc.blocks.any { it.text.text.contains("visible inside wrapper") })
        assertTrue(doc.blocks.any { it.text.text.contains("visible Markdown") })
        assertFalse(doc.blocks.any { it.text.text.contains("<div>") })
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
    fun keepsSvgWrappedByUnsupportedHtmlContainers() {
        val source = """
            <div align="center">
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 20 10">
              <rect width="20" height="10"/>
            </svg>
            <p>SVG caption retained</p>
            </div>

            Following paragraph retained.
        """.trimIndent()
        val doc = MarkdownAstParser.parse(source)
        assertTrue(doc.blocks.any { it.kind == BlockKind.IMAGE && it.rawContent?.contains("<svg") == true })
        assertTrue(doc.blocks.any { it.text.text.contains("SVG caption retained") })
        assertTrue(doc.blocks.any { it.text.text.contains("Following paragraph retained") })
    }

    @Test
    fun doesNotExtractSvgFromInlineCodeOrFencedCode() {
        val tick = 96.toChar().toString()
        val source = tick + "<svg>literal</svg>" + tick + "\n\n" +
            tick.repeat(3) + "html\n<svg>code sample</svg>\n" + tick.repeat(3)
        val doc = MarkdownAstParser.parse(source)
        assertFalse(doc.blocks.any { it.kind == BlockKind.IMAGE })
        assertTrue(doc.blocks.any { it.text.text.contains("<svg>literal</svg>") })
        assertTrue(doc.blocks.any { it.kind == BlockKind.CODE && it.text.text.contains("<svg>code sample</svg>") })
    }

    @Test
    fun keepsNestedListParagraphsQuotesAndCode() {
        val fence = 96.toChar().toString().repeat(3)
        val source = listOf(
            "1. First item",
            "   * Nested item",
            "     - Deep item",
            "   > Nested quote",
            "   > second quote line",
            "",
            "   " + fence + "bash",
            "   echo nested",
            "   " + fence,
            "",
            "   Continuation paragraph.",
        ).joinToString("\n")
        val doc = MarkdownAstParser.parse(source)
        assertTrue(doc.blocks.any { it.kind == BlockKind.LIST && it.level == 0 })
        assertTrue(doc.blocks.any { it.kind == BlockKind.LIST && it.level >= 1 })
        assertTrue(doc.blocks.any { it.kind == BlockKind.QUOTE && it.text.text.contains("Nested quote") })
        assertTrue(doc.blocks.any { it.kind == BlockKind.CODE && it.text.text.contains("echo nested") })
        assertTrue(doc.blocks.any { it.kind == BlockKind.PARAGRAPH && it.text.text.contains("Continuation paragraph") })
    }
    @Test
    fun parsesDisplayMathAsItsOwnBlock() {
        val doc = MarkdownAstParser.parse("\$\$\\frac{a}{b}\$\$")
        assertTrue(doc.blocks.any { it.kind == BlockKind.MATH && it.text.text.contains("⁄") })
    }
    @Test
    fun parsesTheCompleteEightHundredLineRegressionDocument() {
        val source = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("markdown/MarkdownFullSyntaxRegression.md")
        ).bufferedReader().use { it.readText() }
        assertTrue(source.lineSequence().count() >= 800)

        val doc = MarkdownAstParser.parse(source)
        val renderedText = doc.blocks.joinToString("\n") {
            it.text.text + "\n" + it.rawContent.orEmpty()
        }

        assertTrue(doc.blocks.any { it.kind == BlockKind.TABLE })
        assertTrue(doc.blocks.count { it.kind == BlockKind.IMAGE && it.rawContent != null } >= 5)
        assertTrue(doc.blocks.count { it.kind == BlockKind.MATH } >= 2)
        assertTrue(doc.blocks.count { it.kind == BlockKind.CODE } >= 3)
        assertTrue(doc.blocks.any { it.kind == BlockKind.LIST && it.marker == "☑" })
        assertTrue(renderedText.contains("9.6 响应式横幅"))
        assertTrue(renderedText.contains("Following paragraph") || renderedText.contains("纯矢量波浪"))
        assertTrue(doc.rawMarkdown == source)
    }

    @Test
    fun preservesEscapedTexDelimitersThroughCommonMarkParsing() {
        val doc = MarkdownAstParser.parse("Inline \\(x^2\\) text\n\n\\[a+b\\]")
        assertTrue(doc.blocks.any { it.kind == BlockKind.PARAGRAPH && it.text.text.contains("x²") })
        assertTrue(doc.blocks.any { it.kind == BlockKind.MATH && it.text.text.contains("a+b") })
    }

}
