package com.lume.reader.data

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
    /** 阅读方向：0 = 左右翻页，1 = 上下滚动 */
    val readMode: Int = 0,
    /** 阅读时保持屏幕常亮 */
    val keepAwake: Boolean = false,
    /** 应用主题：0 跟随系统，1 浅色，2 深色 */
    val themeMode: Int = 0,
    /** 动态取色（Android 12+） */
    val dynamicColor: Boolean = false,
    /** 主题种子色索引 */
    val seed: Int = 0,
    /** 书库视图：0 网格，1 列表 */
    val libraryView: Int = 0,
    /** 桌面图标样式：0 绿色，1 羊皮纸，2 绿茶，3 夜间，4 纯黑，5 单色浅，6 单色深，7 线性。 */
    val appIcon: Int = 0,
)


/** Markdown 的独立设置档案；不与 EPUB 的排版参数共用 DataStore key。 */
data class MarkdownSettings(
    val fontSize: Int = 18,
    val fontFamily: Int = 0,
    val customFont: String? = null,
    val paper: Int = 0,
)

/** PDF 固定版式设置，只控制页面滚动方向：0 左右，1 上下。 */
data class PdfSettings(
    val scrollDirection: Int = 1,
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
        val READ_MODE = intPreferencesKey("read_mode")
        val KEEP_AWAKE = booleanPreferencesKey("keep_awake")
        val THEME_MODE = intPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val SEED = intPreferencesKey("seed")
        val LIBRARY_VIEW = intPreferencesKey("library_view")
        val APP_ICON = intPreferencesKey("app_icon")
        val MD_FONT_SIZE = intPreferencesKey("md_font_size")
        val MD_FONT_FAMILY = intPreferencesKey("md_font_family")
        val MD_CUSTOM_FONT = stringPreferencesKey("md_custom_font")
        val MD_PAPER = intPreferencesKey("md_paper")
        val PDF_SCROLL_DIRECTION = intPreferencesKey("pdf_scroll_direction")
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
            readMode = p[Keys.READ_MODE] ?: 0,
            keepAwake = p[Keys.KEEP_AWAKE] ?: false,
            themeMode = p[Keys.THEME_MODE] ?: 0,
            dynamicColor = p[Keys.DYNAMIC] ?: false,
            seed = p[Keys.SEED] ?: 0,
            libraryView = p[Keys.LIBRARY_VIEW] ?: 0,
            appIcon = p[Keys.APP_ICON] ?: 0,
        )
    }.distinctUntilChanged() // DataStore 会把相同的值再发一次；重复发射会牵动主题与整章重排

    /** Markdown 与 EPUB 使用完全独立的设置键，旧版 EPUB 设置值不迁移、不被覆盖。 */
    val markdownSettings: Flow<MarkdownSettings> = context.settingsStore.data.map { p ->
        MarkdownSettings(
            fontSize = p[Keys.MD_FONT_SIZE] ?: 18,
            fontFamily = p[Keys.MD_FONT_FAMILY] ?: 0,
            customFont = p[Keys.MD_CUSTOM_FONT],
            paper = p[Keys.MD_PAPER] ?: 0,
        )
    }.distinctUntilChanged()

    val pdfSettings: Flow<PdfSettings> = context.settingsStore.data.map { p ->
        PdfSettings(scrollDirection = p[Keys.PDF_SCROLL_DIRECTION] ?: 1)
    }.distinctUntilChanged()

    suspend fun setMarkdownFontSize(v: Int) = put { it[Keys.MD_FONT_SIZE] = v.coerceIn(12, 34) }
    suspend fun setMarkdownBuiltinFont(v: Int) = put {
        it.remove(Keys.MD_CUSTOM_FONT)
        it[Keys.MD_FONT_FAMILY] = v.coerceIn(0, 2)
    }
    suspend fun setMarkdownCustomFont(v: String?) = put {
        if (v == null) it.remove(Keys.MD_CUSTOM_FONT) else it[Keys.MD_CUSTOM_FONT] = v
    }
    suspend fun setMarkdownPaper(v: Int) = put { it[Keys.MD_PAPER] = v.coerceIn(0, 5) }
    suspend fun setPdfScrollDirection(v: Int) = put { it[Keys.PDF_SCROLL_DIRECTION] = v.coerceIn(0, 1) }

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
    suspend fun setReadMode(v: Int) = put { it[Keys.READ_MODE] = v.coerceIn(0, 1) }
    suspend fun setKeepAwake(v: Boolean) = put { it[Keys.KEEP_AWAKE] = v }
    suspend fun setThemeMode(v: Int) = put { it[Keys.THEME_MODE] = v }
    suspend fun setDynamicColor(v: Boolean) = put { it[Keys.DYNAMIC] = v }
    suspend fun setSeed(v: Int) = put { it[Keys.SEED] = v }
    suspend fun setLibraryView(v: Int) = put { it[Keys.LIBRARY_VIEW] = v }
    suspend fun setAppIcon(v: Int) = put { it[Keys.APP_ICON] = v.coerceIn(0, 7) }

    private suspend fun put(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsStore.edit { block(it) }
    }
}
