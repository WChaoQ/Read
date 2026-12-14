package com.lume.reader.ui.sheets

import android.net.Uri
import androidx.compose.runtime.Composable
import com.lume.reader.data.ReaderSettings

/**
 * Markdown 专属设置入口。
 * 只开放字体、字号与纸张配色；阅读方向固定为连续上下滚动。
 */
@Composable
fun MarkdownSettingsSheet(
    settings: ReaderSettings,
    importedFonts: List<String>,
    onDismiss: () -> Unit,
    onFontSize: (Int) -> Unit,
    onFontFamily: (Int) -> Unit,
    onPaper: (Int) -> Unit,
    onKeepAwake: (Boolean) -> Unit,
    onSelectFont: (String?) -> Unit,
    onImportFont: (Uri, (String?) -> Unit) -> Unit,
    onDeleteFont: (String) -> Unit,
) {
    ReaderSettingsSheet(
        settings = settings,
        importedFonts = importedFonts,
        onDismiss = onDismiss,
        onFontSize = onFontSize,
        onLineHeight = {},
        onMargin = {},
        onFontFamily = onFontFamily,
        onReadMode = {},
        onPaper = onPaper,
        onJustify = {},
        onKeepAwake = onKeepAwake,
        onSelectFont = onSelectFont,
        onImportFont = onImportFont,
        onDeleteFont = onDeleteFont,
        showReadMode = false,
        showLineHeight = false,
        showMargin = false,
        showJustify = false,
    )
}
