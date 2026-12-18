package com.wchaoq.reader.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "lume_settings")

data class ReaderSettings(
    /** 正文字号（sp） */
    val fontSize: Int = 18,
    /** 行距倍数 */
    val lineHeight: Float = 1.75f,
    /** 0 = 衬线，1 = 无衬线，2 = 等宽；设置了 customFont 时优先使用自定义字体 */
    val fontFamily: Int = 0,
    /** 自定义字体文件名（位于 filesDir/fonts），null 表示使用内置字体 */
    val customFont: String? = null,
    /** 阅读配色：0 跟随系统，1 纸白，2 米黄，3 深色 */
    val paper: Int = 0,
    /** 左右页边距（dp） */
    val margin: Int = 22,
    /** 段落两端对齐 */
    val justify: Boolean = true,
    /** 阅读方向：true = 上下连续滚动，false = 左右分页。 */
    val verticalScroll: Boolean = true,
    /** Horizontal page transition: 0 = translate both pages, 1 = overlay current page. */
    val pageAnimation: Int = 0,
    /** 应用主题：0 跟随系统，1 浅色，2 深色 */
    val themeMode: Int = 0,
    /** 固定主题色索引；6 表示 Android 动态取色。 */
    val themePreset: Int = 0,
    /** 桌面图标样式：0 绿色，1 羊皮纸，2 绿茶，3 夜间，4 纯黑，5 单色浅，6 单色深，7 线性。 */
    val appIcon: Int = 0,
)


class SettingsRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE = intPreferencesKey("font_size")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val FONT_FAMILY = intPreferencesKey("font_family")
        val CUSTOM_FONT = stringPreferencesKey("custom_font")
        val PAPER = intPreferencesKey("paper")
        val MARGIN = intPreferencesKey("margin")
        val JUSTIFY = booleanPreferencesKey("justify")
        val VERTICAL_SCROLL = booleanPreferencesKey("vertical_scroll")
        val PAGE_ANIMATION = intPreferencesKey("page_animation")
        val THEME_MODE = intPreferencesKey("theme_mode")
        val THEME_PRESET = intPreferencesKey("theme_preset")
        val APP_ICON = intPreferencesKey("app_icon")
    }

    val settings: Flow<ReaderSettings> = context.settingsStore.data.map { p ->
        ReaderSettings(
            fontSize = p[Keys.FONT_SIZE] ?: 18,
            lineHeight = p[Keys.LINE_HEIGHT] ?: 1.75f,
            fontFamily = p[Keys.FONT_FAMILY] ?: 0,
            customFont = p[Keys.CUSTOM_FONT],
            paper = p[Keys.PAPER] ?: 0,
            margin = p[Keys.MARGIN] ?: 22,
            justify = p[Keys.JUSTIFY] ?: true,
            verticalScroll = p[Keys.VERTICAL_SCROLL] ?: true,
            pageAnimation = p[Keys.PAGE_ANIMATION] ?: 0,
            themeMode = p[Keys.THEME_MODE] ?: 0,
            themePreset = p[Keys.THEME_PRESET] ?: 0,
            appIcon = p[Keys.APP_ICON] ?: 0,
        )
    }.distinctUntilChanged() // DataStore 会把相同的值再发一次；重复发射会牵动主题与整章重排

    /**
     * 切换到内置字体：一次事务里同时清除自定义字体并写入字族编号。
     * 分开写会产生「customFont 已清空但 fontFamily 仍是旧值」的中间态，令正文闪一下旧字体。
     */
    suspend fun setBuiltinFont(family: Int) = put {
        it.remove(Keys.CUSTOM_FONT)
        it[Keys.FONT_FAMILY] = family.coerceIn(0, 2)
    }

    suspend fun setFontSize(v: Int) = put { it[Keys.FONT_SIZE] = v.coerceIn(12, 34) }
    suspend fun setLineHeight(v: Float) = put { it[Keys.LINE_HEIGHT] = v.coerceIn(1.2f, 2.4f) }
    suspend fun setFontFamily(v: Int) = put { it[Keys.FONT_FAMILY] = v.coerceIn(0, 2) }
    suspend fun setCustomFont(v: String?) = put { if (v == null) it.remove(Keys.CUSTOM_FONT) else it[Keys.CUSTOM_FONT] = v }
    suspend fun setPaper(v: Int) = put { it[Keys.PAPER] = v }
    suspend fun setMargin(v: Int) = put { it[Keys.MARGIN] = v.coerceIn(8, 48) }
    suspend fun setJustify(v: Boolean) = put { it[Keys.JUSTIFY] = v }
    suspend fun setVerticalScroll(v: Boolean) = put { it[Keys.VERTICAL_SCROLL] = v }
    suspend fun setPageAnimation(v: Int) = put { it[Keys.PAGE_ANIMATION] = v.coerceIn(0, 1) }
    suspend fun setThemeMode(v: Int) = put { it[Keys.THEME_MODE] = v }
    suspend fun setThemePreset(v: Int) = put { it[Keys.THEME_PRESET] = v.coerceIn(0, 6) }
    suspend fun setAppIcon(v: Int) = put { it[Keys.APP_ICON] = v.coerceIn(0, 7) }

    private suspend fun put(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsStore.edit { block(it) }
    }
}
