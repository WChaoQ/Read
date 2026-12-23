package com.wchaoq.reader.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wchaoq.reader.R
import com.wchaoq.reader.data.ReaderSettings

private val FONT_MIMES = arrayOf(
    "font/ttf", "font/otf", "font/ttc",
    "application/x-font-ttf", "application/x-font-otf",
    "application/x-font-opentype", "application/octet-stream",
)

private val themeOptions = listOf(
    "苔绿" to Color(0xFF456B58),
    "海盐蓝" to Color(0xFF526F7C),
    "暖陶" to Color(0xFF98624D),
    "雾紫" to Color(0xFF77677F),
    "橄榄" to Color(0xFF74734F),
    "石墨蓝" to Color(0xFF536477),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    importedFonts: List<String>,
    onBack: () -> Unit,
    onThemeMode: (Int) -> Unit,
    onThemePreset: (Int) -> Unit,
    onAppIcon: (Int) -> Unit,
    onImportFont: (Uri, (String?) -> Unit) -> Unit,
    onDeleteFont: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    var fontHint by remember { mutableStateOf<String?>(null) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFont(uri) { name ->
            fontHint = if (name == null) "无法识别该字体，仅支持 TTF、OTF、TTC" else null
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("设置", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("让阅读更合心意", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "调整应用外观、字体与桌面图标。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsSection("外观", "主题颜色与显示模式")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("主题色", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "选一抹喜欢的颜色",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                    Text(
                                        if (settings.themePreset == 6) "系统动态" else themeOptions.getOrNull(settings.themePreset)?.first ?: "主题",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            themeOptions.forEachIndexed { index, (label, swatch) ->
                                val selected = settings.themePreset == index
                                Column(
                                    Modifier.clip(RoundedCornerShape(14.dp))
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = { onThemePreset(index) },
                                        )
                                        .padding(horizontal = 2.dp, vertical = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        Modifier.size(42.dp).clip(CircleShape)
                                            .background(swatch)
                                            .then(
                                                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val dynamicSelected = settings.themePreset == 6
                            Column(
                                Modifier.clip(RoundedCornerShape(14.dp))
                                    .selectable(
                                        selected = dynamicSelected,
                                        role = Role.RadioButton,
                                        onClick = { onThemePreset(6) },
                                    )
                                    .padding(horizontal = 2.dp, vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    Modifier.size(42.dp).clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .border(
                                            if (dynamicSelected) 3.dp else 1.dp,
                                            if (dynamicSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (dynamicSelected) Icon(Icons.Rounded.Check, null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(19.dp))
                                    else Icon(Icons.Rounded.Palette, null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(19.dp))
                                }
                                Text("动态", style = MaterialTheme.typography.labelSmall,
                                    color = if (dynamicSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("显示模式", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsSection("字体管理", "导入自己的字体，让正文更舒服")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (importedFonts.isEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Icon(Icons.Rounded.FontDownload, null,
                                        Modifier.padding(11.dp).size(22.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("还没有自定义字体", style = MaterialTheme.typography.titleSmall)
                                    Text("支持 TTF、OTF 和 TTC 格式",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            importedFonts.forEachIndexed { index, name ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.FontDownload, null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        name,
                                        Modifier.weight(1f).padding(horizontal = 12.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { onDeleteFont(name) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "删除字体")
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { fontPicker.launch(FONT_MIMES) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Icon(Icons.Rounded.FontDownload, null)
                            Text("导入字体", Modifier.padding(start = 8.dp))
                        }
                        fontHint?.let {
                            Text(it, color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsSection("应用图标", "选择显示在桌面上的图标")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val appIcons = listOf(
                            "绿色" to R.drawable.ic_app_green,
                            "羊皮纸" to R.drawable.ic_app_parchment,
                            "绿茶" to R.drawable.ic_app_tea,
                            "夜间" to R.drawable.ic_app_night,
                            "纯黑" to R.drawable.ic_app_black,
                            "单色浅" to R.drawable.ic_app_mono_light,
                            "单色深" to R.drawable.ic_app_mono_dark,
                            "线性" to R.drawable.ic_app_linear,
                        )
                        appIcons.chunked(4).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { item ->
                                    val index = appIcons.indexOf(item)
                                    val selected = settings.appIcon == index
                                    Column(
                                        Modifier.weight(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.secondaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainer,
                                            )
                                            .border(
                                                if (selected) 1.5.dp else 1.dp,
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                                RoundedCornerShape(18.dp),
                                            )
                                            .selectable(
                                                selected = selected,
                                                role = Role.RadioButton,
                                                onClick = { onAppIcon(index) },
                                            )
                                            .padding(vertical = 13.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Image(
                                            painterResource(item.second),
                                            contentDescription = null,
                                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)),
                                        )
                                        Text(
                                            item.first,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsSection(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
