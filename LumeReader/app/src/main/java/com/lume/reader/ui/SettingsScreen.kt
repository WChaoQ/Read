package com.lume.reader.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lume.reader.R
import com.lume.reader.data.ReaderSettings

private val FONT_MIMES = arrayOf(
    "font/ttf", "font/otf", "font/ttc",
    "application/x-font-ttf", "application/x-font-otf",
    "application/x-font-opentype", "application/octet-stream",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    importedFonts: List<String>,
    onBack: () -> Unit,
    onThemeMode: (Int) -> Unit,
    onThemeColor: (String) -> Unit,
    onAppIcon: (Int) -> Unit,
    onSelectFont: (String?) -> Unit,
    onImportFont: (Uri, (String?) -> Unit) -> Unit,
    onDeleteFont: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    var draft by remember(settings.themeColor) { mutableStateOf(settings.themeColor) }
    var fontHint by remember { mutableStateOf<String?>(null) }
    val normalized = draft.trim().let { if (it.startsWith("#")) it else "#$it" }
    val parsed = runCatching { Color(android.graphics.Color.parseColor(normalized)).copy(alpha = 1f) }.getOrNull()
    val valid = parsed != null && (normalized.length == 7 || normalized.length == 9)
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFont(uri) { name ->
            fontHint = if (name == null) "无法识别该字体，仅支持 TTF、OTF、TTC" else null
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.background))
        ),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("设置", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsSection("外观", Icons.Rounded.Palette, "主题与桌面显示")
            SettingsGradientCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("自定义主题色", style = MaterialTheme.typography.titleMedium)
                            Text("应用到书库、设置、阅读面板和目录", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(Modifier.size(42.dp).clip(CircleShape).background(parsed ?: MaterialTheme.colorScheme.primary)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { value -> draft = value.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == '#' }.take(9) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("HEX 色值") },
                        placeholder = { Text("#456B58") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        isError = draft.isNotBlank() && !valid,
                        supportingText = { Text(if (valid) "颜色预览已更新" else "输入 #RRGGBB 或 #AARRGGBB") },
                    )
                    Button(onClick = { if (valid) onThemeColor(normalized.uppercase()) },
                        enabled = valid && normalized.uppercase() != settings.themeColor.uppercase(),
                        modifier = Modifier.fillMaxWidth()) { Text("应用主题色") }
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("显示模式", style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val modes = listOf(
                            Triple("跟随系统", Icons.Rounded.Settings, 0),
                            Triple("浅色", Icons.Rounded.LightMode, 1),
                            Triple("深色", Icons.Rounded.DarkMode, 2),
                        )
                        modes.forEach { (label, icon, index) ->
                            FilterChip(
                                selected = settings.themeMode == index,
                                onClick = { onThemeMode(index) },
                                label = { Text(label) },
                                leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            SettingsSection("字体管理", Icons.Rounded.FontDownload, "导入、启用或删除字体文件")
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("阅读字体", style = MaterialTheme.typography.titleMedium)
                            Text(settings.customFont?.substringBeforeLast('.') ?: listOf("衬线", "无衬线", "等宽").getOrElse(settings.fontFamily) { "衬线" },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilterChip(selected = settings.customFont == null, onClick = { onSelectFont(null) }, label = { Text("默认") })
                    }
                    if (importedFonts.isEmpty()) {
                        Text("尚未导入字体", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        importedFonts.forEach { name ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(if (settings.customFont == name) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { onSelectFont(name) }.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.FontDownload, null,
                                    tint = if (settings.customFont == name) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(name, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = if (settings.customFont == name) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                                if (settings.customFont == name) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                IconButton(onClick = { onDeleteFont(name) }) { Icon(Icons.Rounded.Close, "删除字体") }
                            }
                        }
                    }
                    OutlinedButton(onClick = { fontPicker.launch(FONT_MIMES) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.FontDownload, null)
                        Text("导入字体（TTF / OTF / TTC）", Modifier.padding(start = 8.dp))
                    }
                    fontHint?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }

            SettingsSection("应用图标", Icons.Rounded.Palette, "选择桌面图标样式")
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val appIcons = listOf(
                        "绿色" to R.drawable.ic_app_green, "羊皮纸" to R.drawable.ic_app_parchment,
                        "绿茶" to R.drawable.ic_app_tea, "夜间" to R.drawable.ic_app_night,
                        "纯黑" to R.drawable.ic_app_black, "单色浅" to R.drawable.ic_app_mono_light,
                        "单色深" to R.drawable.ic_app_mono_dark, "线性" to R.drawable.ic_app_linear,
                    )
                    appIcons.chunked(4).forEachIndexed { rowIndex, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { columnIndex, item ->
                                val index = rowIndex * 4 + columnIndex
                                val selected = settings.appIcon == index
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                        .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                        .clickable { onAppIcon(index) }.padding(vertical = 9.dp, horizontal = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Image(painterResource(item.second), item.first, Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
                                    Text(item.first, style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}


@Composable
private fun SettingsGradientCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    )
                )
            )
            .border(
                BorderStroke(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        )
                    )
                ),
                shape,
            ),
    ) { content() }
}

@Composable
private fun SettingsSection(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
