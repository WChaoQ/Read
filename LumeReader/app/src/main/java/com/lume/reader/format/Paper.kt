package com.lume.reader.format

import com.lume.reader.data.ReaderSettings

data class PaperColors(
    val bg: String,
    val fg: String,
    val muted: String,
    val surface: String,
    val border: String,
    val accent: String,
)

object Paper {
    val Light = PaperColors("#FCFCF8", "#20251F", "#687067", "#F1F3EC", "#DDE2D8", "#527A62")
    val Sepia = PaperColors("#F4EBD8", "#42382A", "#766A55", "#ECE0C7", "#DCCDAE", "#8C6941")
    val GreenTea = PaperColors("#EAF1E6", "#29382D", "#637365", "#DFE9DC", "#CAD8C8", "#4D7458")
    val Dark = PaperColors("#171B19", "#E4E9E2", "#A2ADA3", "#222925", "#343E37", "#9AC5A4")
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
