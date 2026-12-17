package com.wchaoq.reader.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTocParserTest {

    @Test
    fun `ncx nested navPoint yields hierarchy and ignores docTitle`() {
        val xml = """
            <?xml version="1.0"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
              <head><meta name="dtb:uid" content="id"/></head>
              <docTitle><text>不该出现在目录里的书名</text></docTitle>
              <navMap>
                <navPoint id="v1" playOrder="1">
                  <navLabel><text>第一卷 &amp; 序</text></navLabel>
                  <content src="Text/ch1.xhtml"/>
                  <navPoint id="c1" playOrder="2">
                    <navLabel><text>第一章</text></navLabel>
                    <content src="Text/ch1.xhtml#s1"/>
                    <navPoint id="s1" playOrder="3">
                      <navLabel><text>1.1 小节</text></navLabel>
                      <content src="Text/ch1.xhtml#s1-1"/>
                    </navPoint>
                  </navPoint>
                  <navPoint id="c2" playOrder="4">
                    <navLabel><text>第二章</text></navLabel>
                    <content src="../Text/ch2.xhtml"/>
                  </navPoint>
                </navPoint>
              </navMap>
            </ncx>
        """.trimIndent()

        val out = NavTocParser.parseNcx(xml, "OEBPS")
        assertEquals(4, out.size)
        assertEquals(listOf(0, 1, 2, 1), out.map { it.level })
        assertEquals(listOf("第一卷 & 序", "第一章", "1.1 小节", "第二章"), out.map { it.title })
        assertEquals("OEBPS/Text/ch1.xhtml", out[0].path)
        assertEquals("s1", out[1].fragment)
        assertEquals("s1-1", out[2].fragment)
        assertEquals("Text/ch2.xhtml", out[3].path)
        assertTrue(out.none { it.title.contains("书名") })
    }

    @Test
    fun `ncx group node without content keeps empty path`() {
        val xml = """
            <ncx><navMap>
              <navPoint id="part"><navLabel><text>第一部</text></navLabel>
                <navPoint id="a"><navLabel><text>楔子</text></navLabel><content src="a.xhtml"/></navPoint>
              </navPoint>
            </navMap></ncx>
        """.trimIndent()
        val out = NavTocParser.parseNcx(xml, "")
        assertEquals(listOf("第一部", "楔子"), out.map { it.title })
        assertEquals("", out[0].path)
        assertEquals("a.xhtml", out[1].path)
        assertEquals(0, out[0].level)
        assertEquals(1, out[1].level)
    }

    @Test
    fun `ncx with namespace prefixes is still parsed`() {
        val xml = """
            <ncx:ncx><ncx:navMap>
              <ncx:navPoint><ncx:navLabel><ncx:text>卷一</ncx:text></ncx:navLabel>
                <ncx:content src="p1.xhtml"/>
                <ncx:navPoint><ncx:navLabel><ncx:text>章一</ncx:text></ncx:navLabel>
                  <ncx:content src="p1.xhtml#x"/></ncx:navPoint>
              </ncx:navPoint>
            </ncx:navMap></ncx:ncx>
        """.trimIndent()
        val out = NavTocParser.parseNcx(xml, "")
        assertEquals(listOf("卷一", "章一"), out.map { it.title })
        assertEquals(listOf(0, 1), out.map { it.level })
        assertEquals("x", out[1].fragment)
    }

    @Test
    fun `epub3 nav keeps nested ol hierarchy and only reads toc nav`() {
        val html = """
            <html xmlns:epub="http://www.idpf.org/2007/ops"><body>
              <nav epub:type="landmarks" id="guide"><ol><li><a href="p1.xhtml#start">起点</a></li></ol></nav>
              <nav epub:type="toc" id="toc"><h1>目录</h1><ol>
                <li><a href="Text/ch1.xhtml">第一章</a>
                  <ol>
                    <li><a href="Text/ch1.xhtml#s1">1.1 &amp; 概览</a></li>
                    <li><a href="Text/ch1.xhtml#s2">1.2</a></li>
                  </ol>
                </li>
                <li><span>第二部：远行</span>
                  <ol><li><a href="Text/ch2.xhtml">第二章</a></li></ol>
                </li>
              </ol></nav>
            </body></html>
        """.trimIndent()

        val out = NavTocParser.parseNav(html, "OEBPS")
        assertEquals(5, out.size)
        assertEquals(listOf(0, 1, 1, 0, 1), out.map { it.level })
        assertEquals(listOf("第一章", "1.1 & 概览", "1.2", "第二部：远行", "第二章"), out.map { it.title })
        assertEquals("", out[3].path)                 // 纯分组节点没有地址
        assertEquals("OEBPS/Text/ch1.xhtml", out[0].path)
        assertEquals("s1", out[1].fragment)
        assertEquals("OEBPS/Text/ch2.xhtml", out[4].path)
        assertTrue(out.none { it.title.contains("起点") })  // landmarks 未被混入
        assertTrue(out.none { it.title.contains("目录") })  // nav 内的 h1 不是 li
    }

    @Test
    fun `nav fragment is percent decoded`() {
        val html = """<nav epub:type="toc"><ol><li><a href="c1.xhtml#%E7%AC%AC1%E8%8A%82">小节</a></li></ol></nav>"""
        val out = NavTocParser.parseNav(html, "")
        assertEquals(1, out.size)
        assertEquals("第1节", out[0].fragment)
    }

    @Test
    fun `nav with unclosed li does not stack levels forever`() {
        val html = """
            <nav epub:type="toc"><ol>
              <li><a href="a.xhtml">A</a>
              <li><a href="b.xhtml">B</a>
            </ol></nav>
        """.trimIndent()
        val out = NavTocParser.parseNav(html, "")
        assertEquals(listOf("A", "B"), out.map { it.title })
        assertEquals(listOf(0, 0), out.map { it.level })
    }

    @Test
    fun `empty or malformed input returns no entries`() {
        assertTrue(NavTocParser.parseNcx("", "").isEmpty())
        assertTrue(NavTocParser.parseNav("<html><body>no toc</body></html>", "").isEmpty())
        assertTrue(NavTocParser.parseNcx("<ncx><navMap></navMap></ncx>", "").isEmpty())
    }

    @Test
    fun `comments and whitespace do not leak into titles`() {
        val xml = """
            <ncx><navMap>
              <!-- <navPoint><navLabel><text>假的</text></navLabel></navPoint> -->
              <navPoint><navLabel><text>  真实  标题  </text></navLabel><content src="c.xhtml"/></navPoint>
            </navMap></ncx>
        """.trimIndent()
        val out = NavTocParser.parseNcx(xml, "")
        assertEquals(listOf("真实 标题"), out.map { it.title })
    }
}
