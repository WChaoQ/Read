package com.wchaoq.reader.format

import com.wchaoq.reader.data.ReaderSettings

data class PaperColors(
    val bg: String,
    val fg: String,
    val muted: String,
    val surface: String,
    val border: String,
    val accent: String,
)

object Paper {
    // Warm gray / soft white
    val Light = PaperColors("#EAEAEF", "#2C2C2C", "#66666D", "#F2F2F5", "#D5D5DC", "#526F7C")
    // Classic warm parchment
    val Sepia = PaperColors("#F4ECD8", "#5B4636", "#786653", "#EEE3CC", "#DCCEB5", "#8C6941")
    // Soft bean-sprout green
    val GreenTea = PaperColors("#C7EDCC", "#2E3A2F", "#59685A", "#B9E1BF", "#A5CDAA", "#456B58")
    // Night charcoal with comfortable medium-light text
    val Dark = PaperColors("#1E1E1E", "#B0B0B0", "#9A9A9A", "#282828", "#3A3A3A", "#A8C7AD")
    // Kept as an optional extra-low-light mode
    val PureBlack = PaperColors("#000000", "#E6E6E6", "#999999", "#111111", "#292929", "#A8C7AD")

    fun of(settings: ReaderSettings, systemDark: Boolean): PaperColors = when (settings.paper) {
        1 -> Light
        2 -> Sepia
        3 -> GreenTea
        4 -> Dark
        5 -> PureBlack
        else -> if (systemDark) Dark else Light
    }

    fun isDark(colors: PaperColors): Boolean = colors == Dark || colors == PureBlack
}
