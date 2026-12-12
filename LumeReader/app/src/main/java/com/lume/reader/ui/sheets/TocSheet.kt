package com.lume.reader.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lume.reader.data.Bookmark
import com.lume.reader.data.TocItem
import com.lume.reader.vm.ReaderKind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 目录 / 书签面板。目录按 [TocItem.level] 还原树形层级：
 * 逐层缩进、父节点可折叠展开、当前章节所在路径自动展开。
 * 折叠状态只按目录项 id 记录，滚动与重组都不会丢失。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TocSheet(
    toc: List<TocItem>,
    currentChapter: Int,
    kind: ReaderKind,
    bookmarks: List<Bookmark>,
    onSelect: (TocItem) -> Unit,
    onSelectBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onDismiss: () -> Unit,
    currentPage: Int = -1,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) }

    val ids = remember(toc) { toc.map { it.id } }
    val layout = remember(toc) { TocTree.layout(toc.map { it.level }) }
    var collapsed by remember(toc) { mutableStateOf(emptySet<String>()) }

    val activeIndex = remember(toc, currentChapter, currentPage, kind) {
        when (kind) {
            ReaderKind.EPUB -> toc.indexOfFirst { it.chapterIndex == currentChapter && it.navigable }
            ReaderKind.PDF -> toc.indexOfFirst { it.chapterIndex == currentPage }
            else -> -1
        }
    }

    val listState = rememberLazyListState()
    // 只在「当前位置变化 / 目录内容变化」时展开祖先并定位；不依赖 collapsed，
    // 否则用户主动折叠当前章节所在分组后会被立刻重新展开、列表也被强行拉回。
    val latestCollapsed = rememberUpdatedState(collapsed)
    LaunchedEffect(activeIndex, layout) {
        if (activeIndex < 0) return@LaunchedEffect
        val ancestors = TocTree.ancestorIds(layout, activeIndex, ids).toSet()
        val now = latestCollapsed.value
        val next = now - ancestors
        if (next.size != now.size) collapsed = next
        // 打开目录时把正在读的章节滚进视野，几百章的书不必从头往下翻
        val pos = TocTree.visible(layout, next, ids).indexOf(activeIndex)
        if (pos > 2) listState.scrollToItem(pos - 2)
    }

    val visible = remember(layout, collapsed, ids) { TocTree.visible(layout, collapsed, ids) }
    val collapsible = remember(layout, ids) {
        ids.filterIndexed { i, _ -> layout.hasChildren[i] }.toSet()
    }
    val allCollapsed = collapsible.isNotEmpty() && collapsed.containsAll(collapsible)

    val primaryLabel = when (kind) {
        ReaderKind.PDF -> "页码"
        ReaderKind.EPUB -> "目录"
        else -> "章节"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxHeight(0.78f)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (kind == ReaderKind.EPUB) "目录" else "导航",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (tab == 0 && collapsible.isNotEmpty()) {
                    TextButton(onClick = { collapsed = if (allCollapsed) emptySet() else collapsible }) {
                        Text(
                            if (allCollapsed) "全部展开" else "全部折叠",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            TabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
                divider = {},
            ) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text("$primaryLabel · ${toc.size}") },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("书签 · ${bookmarks.size}") },
                )
            }

            Spacer(Modifier.height(8.dp))

            if (tab == 0) {
                if (toc.isEmpty()) {
                    EmptyHint("这份文件没有可用的目录")
                } else {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
                        items(visible, key = { ids[it] }) { index ->
                            val item = toc[index]
                            val hasChildren = layout.hasChildren[index]
                            val isCollapsed = item.id in collapsed
                            val toggle: () -> Unit = {
                                collapsed = if (isCollapsed) collapsed - item.id else collapsed + item.id
                            }
                            TocRow(
                                item = item,
                                depth = layout.depth[index],
                                hasChildren = hasChildren,
                                collapsed = isCollapsed,
                                active = index == activeIndex,
                                onToggle = toggle,
                                onRowClick = {
                                    when {
                                        item.navigable -> onSelect(item)
                                        hasChildren -> toggle()
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                if (bookmarks.isEmpty()) {
                    EmptyHint("还没有书签，阅读时点右上角书签图标即可添加")
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                        items(bookmarks, key = { it.createdAt }) { mark ->
                            Row(
                                Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectBookmark(mark) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        mark.label.ifBlank { "未命名书签" },
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        SimpleDateFormat("M 月 d 日 HH:mm", Locale.CHINA).format(Date(mark.createdAt)) +
                                            " · ${(mark.progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDeleteBookmark(mark) }) {
                                    Icon(
                                        Icons.Outlined.BookmarkRemove,
                                        contentDescription = "删除书签",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TocRow(
    item: TocItem,
    depth: Int,
    hasChildren: Boolean,
    collapsed: Boolean,
    active: Boolean,
    onToggle: () -> Unit,
    onRowClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(
                start = (16 + depth.coerceAtMost(5) * 16).dp,
                top = 10.dp,
                end = 18.dp,
                bottom = 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            if (hasChildren) {
                IconButton(onClick = onToggle, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (collapsed) "展开子目录" else "折叠子目录",
                        tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Box(
                    Modifier
                        .size(if (active) 7.dp else 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) accent else MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
        Spacer(Modifier.size(10.dp))
        Text(
            text = item.title,
            style = if (depth == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = if (hasChildren && depth == 0) FontWeight.SemiBold else null,
            color = if (active) accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
