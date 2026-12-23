package com.wchaoq.reader.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wchaoq.reader.data.Book
import com.wchaoq.reader.ui.components.BookCover

private val importMimeTypes = arrayOf("application/epub+zip", "application/octet-stream")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    books: List<Book>,
    libraryLoaded: Boolean,
    importing: Boolean,
    message: String?,
    onClearMessage: () -> Unit,
    onImportUris: (List<Uri>) -> Unit,
    onOpen: (Book) -> Unit,
    onDelete: (Book) -> Unit,
    onSettings: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImportUris(uris)
    }
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<Book?>(null) }
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var recentOnly by remember { mutableStateOf(false) }

    val recentBook = remember(books) {
        books.asSequence().filter { it.lastOpenedAt > 0L }.maxByOrNull { it.lastOpenedAt }
    }
    val visibleBooks = remember(books, query, recentOnly) {
        books.asSequence()
            .filter { !recentOnly || it.lastOpenedAt > 0L }
            .filter {
                query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) ||
                    it.author.orEmpty().contains(query.trim(), ignoreCase = true)
            }
            .sortedWith(compareByDescending<Book> { it.lastOpenedAt }.thenBy { it.title.lowercase() })
            .toList()
    }

    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            onClearMessage()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("书架", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            if (books.isEmpty()) "收藏值得反复阅读的故事"
                            else "${books.size} 本藏书",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) query = ""
                    }) {
                        Icon(
                            if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchExpanded) "关闭搜索" else "搜索书籍",
                        )
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            FilledTonalButton(
                onClick = { picker.launch(importMimeTypes) },
                modifier = Modifier.height(52.dp),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text("导入书籍", Modifier.padding(start = 8.dp))
            }
        },
    ) { padding ->
        when {
            !libraryLoaded -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            books.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Icon(
                            Icons.Rounded.AutoStories,
                            contentDescription = null,
                            modifier = Modifier.padding(26.dp).size(46.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Text("留一点时间给好故事", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "导入 EPUB，开启你的私人阅读空间。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = { picker.launch(importMimeTypes) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("添加第一本书", Modifier.padding(start = 8.dp))
                    }
                }
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 144.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                if (searchExpanded) {
                    item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            placeholder = { Text("搜索书名或作者") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        )
                    }
                }

                item(key = "library-heading", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (!searchExpanded && recentBook != null && !recentOnly) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("继续阅读", style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.weight(1f))
                                    Text("最近打开", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Card(
                                    onClick = { onOpen(recentBook) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(24.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        BookCover(
                                            book = recentBook,
                                            modifier = Modifier.size(width = 78.dp, height = 112.dp),
                                            corner = 12.dp,
                                            titleSize = 11,
                                        )
                                        Column(
                                            Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text("正在读", style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary)
                                            Text(
                                                recentBook.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            recentBook.author?.takeIf { it.isNotBlank() }?.let {
                                                Text(it, style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            val progress = recentBook.progress.coerceIn(0f, 1f)
                                            LinearProgressIndicator(
                                                progress = { progress },
                                                modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            )
                                            Text("${(progress * 100).toInt()}% · 继续阅读",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth().padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (recentOnly) "阅读记录" else "全部藏书",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    "${visibleBooks.size} 本作品",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LibraryModeItem("全部", !recentOnly) { recentOnly = false }
                                LibraryModeItem("读过", recentOnly) { recentOnly = true }
                            }
                        }
                    }
                }

                if (visibleBooks.isEmpty()) {
                    item(key = "no-results", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Search, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp))
                            Text("没有找到相关书籍", style = MaterialTheme.typography.titleMedium)
                            Text("试试其他书名或作者", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(visibleBooks, key = { it.id }, contentType = { "book-cover" }) { book ->
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Card(
                                onClick = { onOpen(book) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            ) {
                                BookCover(
                                    book = book,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(0.70f),
                                    corner = 18.dp,
                                    titleSize = 12,
                                )
                            }
                            Text(
                                book.title,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            book.author?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    it,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (importing) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("正在导入书籍", style = MaterialTheme.typography.titleMedium)
                        Text("正在读取并解析 EPUB，请稍候…", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    pendingDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null,
                tint = MaterialTheme.colorScheme.error) },
            title = { Text("移除书籍？") },
            text = { Text("将《${book.title}》从书库移除，原始 EPUB 文件不会被删除。") },
            confirmButton = {
                TextButton(onClick = { onDelete(book); pendingDelete = null }) { Text("移除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun LibraryModeItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.large,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
