package com.lume.reader.format

import com.lume.reader.data.ReaderSettings

/** 阅读配色。 */
data class PaperColors(
    val bg: String,
    val fg: String,
    val muted: String,
    val surface: String,
    val border: String,
    val accent: String,
)

object Paper {

    val Light = PaperColors("#FFFCF8", "#1B1B1F", "#61616B", "#F2EFE8", "#E2DED6", "#5A57D9")
    val Sepia = PaperColors("#F6ECD9", "#3E3226", "#7A6A55", "#EFE2C8", "#DFCFAF", "#8A5A2B")
    val Dark = PaperColors("#121317", "#DADAE2", "#9A9AA6", "#1E2026", "#2C2F38", "#B9B4FF")

    /**
     * 与设置面板的四项一一对应：0 跟随系统、1 纸白、2 米黄、3 夜间。
     * 顺序曾与面板错位（纸白实际落到米黄、米黄落到夜间），此处按面板语义修正。
     */
    fun of(settings: ReaderSettings, systemDark: Boolean): PaperColors = when (settings.paper) {
        1 -> Light
        2 -> Sepia
        3 -> Dark
        else -> if (systemDark) Dark else Light
    }

    fun isDark(colors: PaperColors): Boolean = colors == Dark
}
