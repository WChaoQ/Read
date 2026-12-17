package com.wchaoq.reader.format

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlBlocksTest {

    @Test
    fun `preprocess strips non-content tags and keeps only body`() {
        val html = """
            <html><head><title>T</title><link rel="stylesheet" href="a.css"/><meta charset="utf-8"/></head>
            <body><script>var x = 1 < 2;</script><style>p{color:red}</style><p>Hello &amp; world</p></body></html>
        """.trimIndent()
        val out = HtmlBlocks.preprocess(html)
        assertFalse(out.contains("<script"))
        assertFalse(out.contains("<head"))
        assertFalse(out.contains("<link"))
        assertFalse(out.contains("<meta"))
        assertFalse(out.contains("color:red"))
        assertFalse(out.contains("</body>"))
        assertTrue(out.contains("<p>Hello &amp; world</p>"))
    }

    @Test
    fun `svg image becomes img while vector text is dropped`() {
        val out = HtmlBlocks.preprocess(
            """<body><svg xmlns="http://www.w3.org/2000/svg" width="100"><text>vector</text>""" +
                """<image xlink:href="../Images/cover.jpg"/></svg><p>x</p></body>"""
        )
        assertTrue(out.contains("<img src=\"../Images/cover.jpg\"/>"))
        assertFalse(out.contains("vector"))
        assertTrue(out.contains("<p>x</p>"))
    }

    @Test
    fun `parse produces heading paragraph and list blocks`() {
        val blocks = HtmlBlocks.parse(
            "<body><h1>Chapter 1</h1><p>Hello <b>bold</b> world</p><ul><li>one</li><li>two</li></ul></body>"
        )
        assertEquals(4, blocks.size)
        assertEquals(BlockKind.HEADING, blocks[0].kind)
        assertEquals(1, blocks[0].level)
        assertEquals("Chapter 1", blocks[0].text.text)
        assertEquals(BlockKind.PARAGRAPH, blocks[1].kind)
        assertEquals("Hello bold world", blocks[1].text.text)
        assertTrue(blocks[1].text.spanStyles.any { it.item.fontWeight == FontWeight.SemiBold })
        assertEquals(BlockKind.LIST, blocks[2].kind)
        assertEquals("•", blocks[2].marker)
        assertEquals("two", blocks[3].text.text)
    }

    @Test
    fun `table is parsed into a TABLE block with rows`() {
        val blocks = HtmlBlocks.parse(
            "<body><p>before</p><table><tr><th>A</th><th>B</th></tr>" +
                "<tr><td>1</td><td>2</td></tr></table><p>after</p></body>"
        )
        val table = blocks.first { it.kind == BlockKind.TABLE }
        assertEquals(listOf(listOf("A", "B"), listOf("1", "2")), table.rows)
        assertEquals("before", blocks.first().text.text)
        assertEquals("after", blocks.last().text.text)
    }

    @Test
    fun `ragged table rows are padded to the widest row`() {
        val blocks = HtmlBlocks.parse(
            "<body><table><tr><th>A</th><th>B</th></tr><tr><td>1</td></tr></table></body>"
        )
        val table = blocks.first { it.kind == BlockKind.TABLE }
        assertEquals(listOf("1", ""), table.rows[1])
    }

    @Test
    fun `unclosed inline tag does not leak style into the next block`() {
        val blocks = HtmlBlocks.parse("<body><p><b>bold text</p><p>plain</p></body>")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0].text.spanStyles.isNotEmpty())
        assertTrue(blocks[1].text.spanStyles.isEmpty())
    }

    @Test
    fun `anchor href becomes a url annotation`() {
        val blocks = HtmlBlocks.parse("""<body><p>see <a href="ch2.xhtml">next</a> page</p></body>""")
        val p = blocks.first()
        val anns = p.text.getStringAnnotations("url", 0, p.text.length)
        assertEquals(1, anns.size)
        assertEquals("ch2.xhtml", anns[0].item)
        assertEquals("next", p.text.text.substring(anns[0].start, anns[0].end))
    }

    @Test
    fun `image src resolves against base dir and keeps declared ratio`() {
        val blocks = HtmlBlocks.parse(
            """<body><img src="../Images/a.png" width="100" height="200"/></body>""",
            "OEBPS/text",
        )
        val img = blocks.first()
        assertEquals(BlockKind.IMAGE, img.kind)
        assertEquals("OEBPS/Images/a.png", img.imagePath)
        assertEquals(2.0f, img.imageRatio, 0.01f)
    }

    @Test
    fun `whitespace and entities are normalized`() {
        val blocks = HtmlBlocks.parse("<body><p>  hello \n\t  world  </p></body>")
        assertEquals("hello world", blocks.first().text.text)
        assertEquals("A & B … —", HtmlBlocks.decode("A &amp; B &hellip; &mdash;"))
        assertEquals("中", HtmlBlocks.decode("&#x4E2D;"))
    }

    @Test
    fun `element id becomes a block anchor for toc fragments`() {
        val blocks = HtmlBlocks.parse(
            """<body><h2 id="sec1">第一节</h2><p id="p2">正文</p><p>无 id</p></body>"""
        )
        assertEquals(3, blocks.size)
        assertEquals("sec1", blocks[0].anchor)
        assertEquals("p2", blocks[1].anchor)
        assertEquals(null, blocks[2].anchor)
    }

    @Test
    fun `wrapper id attaches only to the first inner block`() {
        val blocks = HtmlBlocks.parse("""<body><div id="wrap"><p>段落</p><p>第二段</p></div></body>""")
        assertEquals(2, blocks.size)
        assertEquals("wrap", blocks[0].anchor)
        assertEquals(null, blocks[1].anchor)
    }

    @Test
    fun `image and table ids are kept as anchors`() {
        val blocks = HtmlBlocks.parse(
            """<body><img id="fig1" src="a.png"/><table id="t1"><tr><td>x</td></tr></table></body>"""
        )
        assertEquals(2, blocks.size)
        assertEquals("fig1", blocks[0].anchor)
        assertEquals("t1", blocks[1].anchor)
    }
}
