package com.lume.reader.ui.sheets

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lume.reader.data.ReaderSettings
import com.lume.reader.format.Paper
import com.lume.reader.format.PaperColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 字体导入的选择器类型：font 系列 MIME 覆盖常见文件管理器，x-font 前缀是老式声明，
 * application/octet-stream 作为兜底——部分文件管理器把 ttf/otf 归为未知二进制。
 * 真正是否支持仍由 FontStore.isSupported 校验，选错会给出提示。
 */
private val FONT_MIMES = arrayOf(
    "font/ttf", "font/otf", "font/ttc",
    "application/x-font-ttf", "application/x-font-otf", "application/x-font-opentype",
    "application/octet-stream",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    settings: ReaderSettings,
    importedFonts: List<String>,
    onDismiss: () -> Unit,
    onFontSize: (Int) -> Unit,
    onLineHeight: (Float) -> Unit,
    onMargin: (Int) -> Unit,
    onFontFamily: (Int) -> Unit,
    onReadMode: (Int) -> Unit,
    onPaper: (Int) -> Unit,
    onJustify: (Boolean) -> Unit,
    onKeepAwake: (Boolean) -> Unit,
    onSelectFont: (String?) -> Unit,
    onImportFont: (Uri, (String?) -> Unit) -> Unit,
    onDeleteFont: (String) -> Unit,
    showReadMode: Boolean = true,
    showLineHeight: Boolean = true,
    showMargin: Boolean = true,
    showJustify: Boolean = true,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fontHint by remember { mutableStateOf<String?>(null) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onImportFont(uri) { name ->
                if (name != null) {
                    onSelectFont(name)
                    fontHint = null
                } else {
                    fontHint = "无法识别该字体，仅支持 ttf / otf / ttc 文件"
                }
            }
        }
    }
    // 与目录面板（TocSheet）保持同样的高度：两者都在 fillMaxHeight(0.78f) 内，
    // 呼出任一面板时正文被遮挡的比例一致，观感统一。
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.78f)) {
            // 标题栏常驻，不随设置项滚动
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text("阅读设置", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "关闭设置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 14.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (showReadMode) {
                // ---------------------------------------------------------- 阅读方式
                SectionLabel(Icons.Rounded.AutoStories, "阅读方式")
                SettingsCard {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("左右翻页", "上下滚动").forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = settings.readMode == index,
                                    onClick = { onReadMode(index) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                                    label = { Text(label, fontSize = 13.sp) },
                                )
                            }
                        }
                        Text(
                            "上下滚动为连续阅读，只靠滑动翻页；左右翻页可点击屏幕两侧。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }

                }

                // ---------------------------------------------------------- 文字与排版
                SectionLabel(Icons.Rounded.FormatSize, "文字与排版")
                SettingsCard {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.FormatSize,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("字号", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${settings.fontSize} sp · 范围 12–34",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { onFontSize(settings.fontSize - 1) },
                                enabled = settings.fontSize > 12,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Rounded.Remove, "减小字号", Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            // Aa 预览随字号实时变化，调节结果一眼可见
                            Text(
                                "Aa",
                                fontSize = settings.fontSize.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(42.dp),
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(6.dp))
                            FilledTonalIconButton(
                                onClick = { onFontSize(settings.fontSize + 1) },
                                enabled = settings.fontSize < 34,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Rounded.Add, "增大字号", Modifier.size(18.dp))
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        if (showLineHeight) SliderSetting(
                            icon = Icons.Rounded.FormatLineSpacing,
                            label = "行距",
                            valueText = { String.format(Locale.ROOT, "%.2f ×", it) },
                            value = settings.lineHeight,
                            range = 1.2f..2.4f,
                            onCommit = onLineHeight,
                        )
                        if (showLineHeight) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        if (showMargin) SliderSetting(
                            icon = Icons.Rounded.Straighten,
                            label = "页边距",
                            valueText = { "${it.roundToInt()} dp" },
                            value = settings.margin.toFloat(),
                            range = 8f..48f,
                            onCommit = { onMargin(it.roundToInt()) },
                        )
                        if (showMargin) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        if (showJustify) SwitchItem(
                            icon = Icons.Rounded.FormatAlignJustify,
                            title = "两端对齐",
                            subtitle = "段落左右边缘对齐，标题与代码保持左对齐",
                            checked = settings.justify,
                            onCheckedChange = onJustify,
                        )
                    }
                }

                // ---------------------------------------------------------- 字体
                SectionLabel(Icons.Rounded.TextFields, "字体")
                SettingsCard {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("衬线", "无衬线", "等宽").forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = settings.customFont == null && settings.fontFamily == index,
                                    onClick = { onFontFamily(index) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                                    label = { Text(label, fontSize = 13.sp) },
                                )
                            }
                        }
                        if (importedFonts.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "已导入字体",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(importedFonts, key = { it }) { name ->
                                    FontChip(
                                        name = name,
                                        selected = settings.customFont == name,
                                        onSelect = { onSelectFont(name) },
                                        onDelete = { onDeleteFont(name) },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { fontPicker.launch(FONT_MIMES) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.FontDownload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("导入字体（ttf / otf / ttc）", fontSize = 13.sp)
                        }
                        if (fontHint != null) {
                            Text(
                                fontHint.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }

                // ---------------------------------------------------------- 背景
                SectionLabel(Icons.Rounded.Palette, "背景")
                SettingsCard {
                    val papers = listOf(
                        Triple("跟随", 0, null),
                        Triple("纸白", 1, Paper.Light),
                        Triple("米黄", 2, Paper.Sepia),
                        Triple("茶绿", 3, Paper.GreenTea),
                        Triple("夜间", 4, Paper.Dark),
                        Triple("纯黑", 5, Paper.PureBlack),
                    )
                    LazyRow(
                        Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(papers, key = { it.second }) { (label, index, colors) ->
                            PaperSwatch(
                                label = label,
                                colors = colors,
                                selected = settings.paper == index,
                                onClick = { onPaper(index) },
                            )
                        }
                    }
                }

                // ---------------------------------------------------------- 其他
                SectionLabel(Icons.Rounded.FlashOn, "其他")
                SettingsCard {
                    SwitchItem(
                        icon = Icons.Rounded.FlashOn,
                        title = "屏幕常亮",
                        subtitle = "阅读时阻止系统自动熄屏",
                        checked = settings.keepAwake,
                        onCheckedChange = onKeepAwake,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(icon: ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 4.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

/**
 * 滑块拖动时只更新本地值，松手才提交一次：
 * 避免拖动过程每帧写 DataStore 并触发整章重新分页（既卡顿又费电）。
 */
@Composable
private fun SliderSetting(
    icon: ImageVector,
    label: String,
    valueText: (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onCommit: (Float) -> Unit,
) {
    var local by remember { mutableStateOf(value) }
    // 外部提交 / 设置恢复后同步显示值；拖动期间 value 不变，local 可自由变化
    LaunchedEffect(value) { local = value }

    Column(Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                valueText(local),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = local.coerceIn(range.start, range.endInclusive),
            onValueChange = { local = it },
            onValueChangeFinished = { onCommit(local) },
            valueRange = range,
            modifier = Modifier.padding(start = 28.dp),
        )
    }
}

@Composable
private fun SwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingContent = {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) },
    )
}

@Composable
private fun FontChip(
    name: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
            selected = selected,
            onClick = onSelect,
            label = {
                Text(
                    name.substringBeforeLast('.'),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 110.dp),
                )
            },
            leadingIcon = if (selected) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else null,
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "删除字体",
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PaperSwatch(
    label: String,
    colors: PaperColors?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = Color(android.graphics.Color.parseColor(colors?.bg ?: "#E7E2F0"))
    val fg = Color(android.graphics.Color.parseColor(colors?.fg ?: "#5A57D9"))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(bg)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "已选择",
                    tint = if (colors == null) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Text("文", color = fg, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
