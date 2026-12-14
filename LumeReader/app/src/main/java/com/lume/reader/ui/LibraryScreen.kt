package com.lume.reader.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.lume.reader.data.Book
import com.lume.reader.data.ReaderSettings
import com.lume.reader.ui.components.BookCover
import com.lume.reader.ui.sheets.ThemeDialog

private val filters = listOf("全部", "在读", "Markdown", "文本", "EPUB", "PDF")

/**
 * 文件选择器只展示受支持的类型，避免用户在一堆图片/视频里找书。
 * 文本类型（text 通配）覆盖 md 与 txt；epub / pdf 显式声明；
 * application/octet-stream 作为兜底——部分文件管理器会把 .md / .epub 归为未知二进制，
 * 不带上它会导致这些文件在选择器里直接消失。
 */
private val importMimeTypes = arrayOf(
    "text/*",
    "application/pdf",
    "application/epub+zip",
    "application/octet-stream",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    books: List<Book>,
    settings: ReaderSettings,
    importing: Boolean,
    filter: Int,
    query: String,
    message: String?,
    onClearMessage: () -> Unit,
    onFilterChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onImportUris: (List<Uri>) -> Unit,
    onOpen: (Book) -> Unit,
    onDelete: (Book) -> Unit,
    onSetLibraryView: (Int) -> Unit,
    onThemeMode: (Int) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onSeed: (Int) -> Unit,
) {
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImportUris(uris)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var showSearch by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Book?>(null) }
    val gridState = rememberLazyGridState()

    // 书架必须显示系统状态栏与导航栏。阅读器在全屏沉浸时会持久隐藏 systemBars，
    // 若恰好在该状态下返回，窗口仍带着隐藏标记；这里进入书架时无条件恢复，
    // 保证「状态栏有时不显示」不再出现，statusBarsPadding 也能拿到真实高度。
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view)
                .show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onClearMessage()
        }
    }

    val visible = remember(books, filter, query) {
        val filtered = when (filter) {
            1 -> books.filter { it.progress in 0.005f..0.999f }
            2 -> books.filter { it.type.name == "MD" }
            3 -> books.filter { it.type.name == "TXT" }
            4 -> books.filter { it.type.name == "EPUB" }
            5 -> books.filter { it.type.name == "PDF" }
            else -> books
        }
        val q = query.trim()
        if (q.isEmpty()) filtered else filtered.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.fileName.contains(q, ignoreCase = true) ||
                (it.author?.contains(q, ignoreCase = true) == true)
        }
    }

    // 继续阅读：只显示最近读过的一本
    val continueReading = remember(books) {
        // O(n) 单次扫描，避免为了找到最近一本书而复制并排序整个书库。
        books.asSequence()
            .filter { it.lastOpenedAt > 0 && it.progress in 0.0005f..0.999f }
            .maxByOrNull { it.lastOpenedAt }
    }

    // 内容滚到顶栏之下时，顶栏由 surface 渐变为 surfaceContainer：
    // 这是 MD3 的 tonal elevation 表达，替代生硬的投影。
    val elevated by remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        }
    }
    val topBarColor by animateColorAsState(
        targetValue = if (elevated) MaterialTheme.colorScheme.surfaceContainer
        else MaterialTheme.colorScheme.surface,
        label = "topBarColor",
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LibraryTopBar(
                total = books.size,
                visible = if (query.isNotBlank() || filter != 0) visible.size else null,
                showSearch = showSearch,
                query = query,
                containerColor = topBarColor,
                isGrid = settings.libraryView == 0,
                onQueryChange = onQueryChange,
                onToggleSearch = {
                    showSearch = !showSearch
                    if (!showSearch) onQueryChange("")
                },
                onSettings = onSettings,
                onToggleView = { onSetLibraryView(if (settings.libraryView == 0) 1 else 0) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { filePicker.launch(importMimeTypes) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.navigationBarsPadding(),
                icon = {
                    if (importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                    }
                },
                text = { Text(if (importing) "导入中" else "导入") },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = if (settings.libraryView == 0) GridCells.Adaptive(104.dp) else GridCells.Fixed(1),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 128.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            // 网格留足呼吸感；列表模式收紧行距，更接近微信读书的紧凑列表
            verticalArrangement = Arrangement.spacedBy(
                if (settings.libraryView == 0) 18.dp else 4.dp
            ),
        ) {
            if (!libraryLoaded) {\n                item(span = { GridItemSpan(maxLineSpan) }) { LibraryLoading() }\n            } else if (books.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyLibrary(onPickFiles = { filePicker.launch(importMimeTypes) })
                }
            } else {
                if (continueReading != null && query.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            SectionLabel("继续阅读", icon = Icons.Rounded.PlayArrow)
                            Spacer(Modifier.height(10.dp))
                            ContinueCard(book = continueReading, onClick = { onOpen(continueReading) })
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SectionLabel(
                            "全部书籍",
                            trailing = "${visible.size} 本",
                            icon = Icons.Rounded.AutoStories,
                        )
                        Spacer(Modifier.height(10.dp))
                        FilterRow(selected = filter, onSelect = onFilterChange)
                    }
                }

                if (visible.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        NoResultHint()
                    }
                }

                items(visible, key = { it.id }) { book ->
                    if (settings.libraryView == 0) {
                        GridBookCard(
                            book = book,
                            onClick = { onOpen(book) },
                            onLongClick = { pendingDelete = book },
                        )
                    } else {
                        ListBookRow(
                            book = book,
                            onClick = { onOpen(book) },
                            onLongClick = { pendingDelete = book },
                        )
                    }
                }
            }
        }
    }

    if (showTheme) {
        ThemeDialog(
            settings = settings,
            onDismiss = { showTheme = false },
            onThemeMode = onThemeMode,
            onDynamicColor = onDynamicColor,
            onSeed = onSeed,
        )
    }

    pendingDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("移除书籍") },
            text = { Text("将把《${book.title}》移出书库。\n\n源文件不会被删除，仍保留在原位置。") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(book)
                    pendingDelete = null
                }) { Text("移除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

/**
 * 标准 MD3 顶栏：标题区固定 64dp，搜索/统计行固定 48dp，两行总高恒定。
 * 搜索框与统计文字在同一区域内互斥显示，切换时顶栏高度不变，
 * 因此下方书架不会发生任何位移（此前「点击搜索内容下沉」的结构性根治）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    total: Int,
    visible: Int?,
    showSearch: Boolean,
    query: String,
    containerColor: Color,
    isGrid: Boolean,
    onQueryChange: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onSettings: () -> Unit,
    onToggleView: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(color = containerColor) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "LUME READER",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.4.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "书库",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onToggleSearch) {
                        Icon(
                            if (showSearch) Icons.Rounded.Close else Icons.Outlined.Search,
                            contentDescription = if (showSearch) "关闭搜索" else "搜索",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onToggleView) {
                        Icon(
                            if (isGrid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            contentDescription = if (isGrid) "切换为列表" else "切换为网格",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = "设置",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("外观与主题") },
                                leadingIcon = { Icon(Icons.Rounded.Palette, null) },
                                onClick = {
                                    onShowTheme()
                                    menuOpen = false
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                windowInsets = WindowInsets(0, 0, 0, 0),
            )

            // 固定 60dp：非搜索显示统计，搜索时显示胶囊输入框，二者等高。
            // 退出搜索统一用顶栏右上角的 Close，避免与输入框左侧再放一个返回箭头重复。
            Box(
                Modifier.fillMaxWidth().height(60.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (showSearch) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 不锁死高度：TextField 默认 56dp，强制更矮会挤压 placeholder 与前后图标
                        TextField(
                            value = query,
                            onValueChange = onQueryChange,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text("搜索书名、作者或文件名", style = MaterialTheme.typography.bodyMedium)
                            },
                            singleLine = true,
                            shape = CircleShape,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = if (query.isNotEmpty()) {
                                {
                                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "清空",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            } else null,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                                errorIndicatorColor = Color.Transparent,
                                cursorColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                } else {
                    Text(
                        when {
                            visible != null -> "筛选出 $visible 本书"
                            total == 0 -> "本地阅读，安静一点"
                            else -> "共 $total 本书"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

/** 统一的封面比例：宽 / 高，接近常见实体书（约 1 : 1.42）。网格与列表共用。 */
private const val BookCoverAspect = 0.70f

/** 书卡副标题：作者，缺失时回退到格式名；不显示文件大小与阅读进度。 */
private fun bookSubtitle(book: Book): String =
    book.author?.takeIf { it.isNotBlank() } ?: book.type.label

/**
 * 统一的书名排版：网格、列表、继续阅读卡共用同一套字号 / 行高 / 行数。
 * 书名固定占两行高度，保证同一书架里每张卡片严格等高、对齐整齐（参考微信读书）。
 */
@Composable
private fun BookCaption(book: Book, emphasized: Boolean = false) {
    val titleColor = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val subColor = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
    else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        book.title,
        style = MaterialTheme.typography.titleSmall,
        color = titleColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 18.sp,
        modifier = Modifier.height(36.dp),
    )
    Spacer(Modifier.height(3.dp))
    Text(
        bookSubtitle(book),
        style = MaterialTheme.typography.labelSmall,
        color = subColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SectionLabel(title: String, trailing: String? = null, icon: ImageVector? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(12.dp))
        // 细线把标题与数量轻轻连接起来，形成书籍目录式的版面节奏。
        Box(
            Modifier.weight(1f).height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
        )
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ContinueCard(book: Book, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(
                book = book,
                modifier = Modifier.width(66.dp).aspectRatio(BookCoverAspect),
                corner = 10.dp,
                titleSize = 9,
            )
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.width(1.dp).height(62.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "继续阅读",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                BookCaption(book, emphasized = true)
            }
        }
    }
}

@Composable
private fun FilterRow(selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        items(filters.size) { index ->
            FilterChip(
                selected = selected == index,
                onClick = { onSelect(index) },
                label = { Text(filters[index], style = MaterialTheme.typography.labelLarge) },
                leadingIcon = if (selected == index) {
                    {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else null,
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                border = null,
            )
        }
    }
}

@Composable
private fun NoResultHint() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "没有符合条件的书籍",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "换个关键词或筛选条件试试",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridBookCard(book: Book, onClick: () -> Unit, onLongClick: () -> Unit) {
    // 参考微信读书：封面为主体直接呈现，下方只跟书名与作者，无卡片底板、无多余信息。
    // 封面比例恒定、书名固定两行，所有网格单元等高对齐。
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        BookCover(
            book = book,
            modifier = Modifier.fillMaxWidth().aspectRatio(BookCoverAspect),
            corner = 12.dp,
        )
        Spacer(Modifier.height(9.dp))
        BookCaption(book)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListBookRow(book: Book, onClick: () -> Unit, onLongClick: () -> Unit) {
    // 与网格完全同一套视觉语言：同比例封面 + 共用书名组件，仅排布方向不同。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(
            book = book,
            modifier = Modifier.width(58.dp).aspectRatio(BookCoverAspect),
            corner = 10.dp,
            titleSize = 8,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BookCaption(book)
        }
    }
}

@Composable
private fun EmptyLibrary(onPickFiles: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.AutoStories,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "书架还空着",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "支持 Markdown、纯文本、EPUB 与 PDF\n文件只保存在本机，不上传任何地方",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPickFiles, shape = CircleShape) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("选择文件")
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "以源文件方式打开 · 不复制、不改动原文件",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
