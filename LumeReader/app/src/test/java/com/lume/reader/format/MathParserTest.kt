package com.lume.reader.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MathParserTest {
    @Test
    fun extractsDollarDisplayMath() {
        assertEquals("x^2 + y^2", MathParser.extractDisplay("\$\$x^2 + y^2\$\$"))
    }

    @Test
    fun extractsBracketDisplayMath() {
        assertEquals("a+b", MathParser.extractDisplay("\\[a+b\\]"))
    }

    @Test
    fun rendersInlineSuperscriptAndGreekSymbols() {
        assertEquals("E = mc² + α", MathParser.renderInline("E = \$mc^2\$ + \$\\alpha\$"))
    }

    @Test
    fun rendersFractionAndSquareRoot() {
        assertEquals("(a+b)⁄(c)", MathParser.render("\\frac{a+b}{c}"))
        assertEquals("√(x)", MathParser.render("\\sqrt{(x)}"))
    }

    @Test
    fun leavesOrdinaryMarkdownTextUnchanged() {
        assertEquals("plain text", MathParser.renderInline("plain text"))
        assertNotNull(MathParser.extractDisplay("\$\$x\$\$"))
    }
}
