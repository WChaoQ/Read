package com.lume.reader.format

/**
 * Small native TeX-to-Unicode renderer used by the Compose Markdown renderer.
 *
 * It deliberately does not evaluate HTML or JavaScript. It supports the common
 * inline/display notation used in technical Markdown: Greek letters, operators,
 * fractions, roots, superscripts, subscripts and common delimiters.
 */
object MathParser {
    private val greek = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ε", "varepsilon" to "ϵ", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "sigma" to "σ",
        "tau" to "τ", "upsilon" to "υ", "phi" to "φ", "varphi" to "ϕ",
        "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Phi" to "Φ",
        "Psi" to "Ψ", "Omega" to "Ω"
    )
    private val symbols = mapOf(
        "times" to "×", "cdot" to "·", "pm" to "±", "mp" to "∓",
        "div" to "÷", "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥",
        "neq" to "≠", "approx" to "≈", "equiv" to "≡", "infty" to "∞",
        "rightarrow" to "→", "leftarrow" to "←", "leftrightarrow" to "↔",
        "Rightarrow" to "⇒", "Leftarrow" to "⇐", "to" to "→",
        "sum" to "∑", "prod" to "∏", "int" to "∫", "oint" to "∮",
        "partial" to "∂", "nabla" to "∇", "sqrt" to "√",
        "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆",
        "cup" to "∪", "cap" to "∩", "forall" to "∀", "exists" to "∃",
        "therefore" to "∴", "because" to "∵", "ldots" to "…", "cdots" to "⋯",
        "uparrow" to "↑", "downarrow" to "↓", "updownarrow" to "↕", "mapsto" to "↦",
        "hbar" to "ℏ", "ell" to "ℓ",
        "angle" to "∠", "perp" to "⊥", "parallel" to "∥"
    )
    private val superscript = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ'
    )
    private val subscript = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'i' to 'ᵢ', 'j' to 'ⱼ', 'k' to 'ₖ',
        'n' to 'ₙ', 'x' to 'ₓ'
    )

    fun extractDisplay(source: String): String? {
        val value = source.trim()
        return when {
            value.startsWith("\$\$") && value.endsWith("\$\$") && value.length > 4 ->
                value.substring(2, value.length - 2).trim()
            value.startsWith("\\[") && value.endsWith("\\]") ->
                value.substring(2, value.length - 2).trim()
            value.startsWith("\\begin{equation}") && value.contains("\\end{equation}") ->
                value.substringAfter("\\begin{equation}").substringBefore("\\end{equation}").trim()
            else -> null
        }
    }

    fun renderInline(source: String): String {
        val pattern = Regex("""(?s)\\\((.+?)\\\)|(?<!\\)\$(?!\$)(.+?)(?<!\\)\$""")
        return pattern.replace(source) { match ->
            render(match.groups[1]?.value ?: match.groups[2]?.value.orEmpty())
        }
    }

    fun render(source: String): String = TexReader(expandEnvironments(source)).read()

    private fun expandEnvironments(source: String): String {
        val matrix = Regex(
            """\\begin\{(bmatrix|pmatrix|Bmatrix|vmatrix|Vmatrix|matrix)\}([\s\S]*?)\\end\{\1\}"""
        )
        var value = matrix.replace(source) { match ->
            val environment = match.groupValues[1]
            val rows = match.groupValues[2]
                .split(Regex("""\\\\\s*"""))
                .map { it.replace("&", "    ").trim() }
                .filter { it.isNotEmpty() }
            val left = when (environment) {
                "bmatrix" -> "⎡"
                "pmatrix" -> "("
                "Bmatrix" -> "⎧"
                "vmatrix" -> "│"
                "Vmatrix" -> "║"
                else -> " "
            }
            val right = when (environment) {
                "bmatrix" -> "⎤"
                "pmatrix" -> ")"
                "Bmatrix" -> "⎫"
                "vmatrix" -> "│"
                "Vmatrix" -> "║"
                else -> " "
            }
            rows.mapIndexed { index, row ->
                val l = if (environment == "bmatrix" && index > 0) "⎢" else left
                val r = if (environment == "bmatrix" && index < rows.lastIndex) "⎥" else right
                l + " " + row + " " + r
            }.joinToString("\n")
        }
        val aligned = Regex(
            """\\begin\{(aligned|align|alignedat|gathered|gather|multline|cases)\}([\s\S]*?)\\end\{\1\}"""
        )
        value = aligned.replace(value) { match ->
            val environment = match.groupValues[1]
            match.groupValues[2]
                .split(Regex("""\\\\\s*"""))
                .map { row ->
                    val parts = row.split('&').map { it.trim() }
                    if (environment == "cases" && parts.size > 1) {
                        "  " + parts[0] + "    " + parts.drop(1).joinToString(" ")
                    } else parts.joinToString("    ")
                }
                .filter { it.isNotBlank() }
                .joinToString("\n")
        }
        return value
    }

    private class TexReader(private val source: String) {
        private var index = 0

        fun read(): String = parseUntil(null).trim()

        private fun parseUntil(end: Char?): String {
            val out = StringBuilder()
            while (index < source.length) {
                val ch = source[index]
                if (end != null && ch == end) {
                    index++
                    break
                }
                when (ch) {
                    '{' -> { index++; out.append(parseUntil('}')) }
                    '}' -> { index++; if (end == null) out.append(ch) else break }
                    '^' -> { index++; out.append(mapScript(readArgument(), superscript)) }
                    '_' -> { index++; out.append(mapScript(readArgument(), subscript)) }
                    '\\' -> out.append(readCommand())
                    else -> { out.append(ch); index++ }
                }
            }
            return out.toString()
        }

        private fun readArgument(): String {
            while (index < source.length && source[index].isWhitespace()) index++
            if (index >= source.length) return ""
            return if (source[index] == '{') {
                index++
                parseUntil('}')
            } else if (source[index] == '\\') {
                readCommand()
            } else {
                source[index++].toString()
            }
        }

        private fun readCommand(): String {
            index++
            if (index >= source.length) return ""
            if (!source[index].isLetter()) return when (source[index++]) {
                '%', '$', '{', '}', '_', '&', '#' -> source[index - 1].toString()
                ',' -> " "
                ';' -> "  "
                ' ' -> " "
                else -> ""
            }
            val start = index
            while (index < source.length && source[index].isLetter()) index++
            val name = source.substring(start, index)
            return when (name) {
                "frac", "dfrac", "tfrac" -> {
                    val numerator = readArgument()
                    val denominator = readArgument()
                    "($numerator)⁄($denominator)"
                }
                "sqrt" -> "√" + readArgument()
                "text", "mathrm", "mathbf", "mathit", "operatorname" -> readArgument()
                "left", "right", "displaystyle", "limits", "quad", "qquad", "nonumber", "notag" -> ""
                "tag", "label" -> { readArgument(); "" }
                "vec" -> readArgument() + "⃗"
                "hat" -> readArgument() + "̂"
                "bar", "overline" -> readArgument() + "̅"
                "langle" -> "⟨"
                "rangle" -> "⟩"
                "lvert", "vert" -> "|"
                "rvert" -> "|"
                "!", " " -> ""
                else -> greek[name] ?: symbols[name] ?: name
            }
        }

        private fun mapScript(value: String, mapping: Map<Char, Char>): String =
            value.map { mapping[it] ?: it }.joinToString("")
    }
}
