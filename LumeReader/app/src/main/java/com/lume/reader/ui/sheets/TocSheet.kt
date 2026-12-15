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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lume.reader.data.TocItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TocSheet(
    toc: List<TocItem>,
    currentChapter: Int,
    onSelect: (TocItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ids = remember(toc) { toc.map { it.id } }
    val layout = remember(toc) { TocTree.layout(toc.map { it.level }) }
    var collapsed by remember(toc) { mutableStateOf(emptySet<String>()) }
    val activeIndex = remember(toc, currentChapter) {
        toc.indexOfFirst { it.chapterIndex == currentChapter && it.navigable }
    }
    val listState = rememberLazyListState()
    val latestCollapsed = rememberUpdatedState(collapsed)
    LaunchedEffect(activeIndex, layout) {
        if (activeIndex < 0) return@LaunchedEffect
        val ancestors = TocTree.ancestorIds(layout, activeIndex, ids).toSet()
        val now = latestCollapsed.value
        val next = now - ancestors
        if (next.size != now.size) collapsed = next
        val pos = TocTree.visible(layout, next, ids).indexOf(activeIndex)
        if (pos > 2) listState.scrollToItem(pos - 2)
    }
    val visible = remember(layout, collapsed, ids) { TocTree.visible(layout, collapsed, ids) }
    val collapsible = remember(layout, ids) { ids.filterIndexed { i, _ -> layout.hasChildren[i] }.toSet() }
    val allCollapsed = collapsible.isNotEmpty() && collapsed.containsAll(collapsible)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxHeight(0.78f).background(
                Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceContainerLow))
            )
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("目录", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (collapsible.isNotEmpty()) {
                    TextButton(onClick = { collapsed = if (allCollapsed) emptySet() else collapsible }) {
                        Text(if (allCollapsed) "全部展开" else "全部折叠")
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)))
            if (toc.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp), contentAlignment = Alignment.Center) {
                    Text("这份文件没有可用的目录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
                    items(visible, key = { ids[it] }) { index ->
                        val item = toc[index]
                        val hasChildren = layout.hasChildren[index]
                        val isCollapsed = item.id in collapsed
                        val toggle: () -> Unit = { collapsed = if (isCollapsed) collapsed - item.id else collapsed + item.id }
                        TocRow(item, layout.depth[index], hasChildren, isCollapsed, index == activeIndex, toggle) {
                            when {
                                item.navigable -> onSelect(item)
                                hasChildren -> toggle()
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
        Modifier.fillMaxWidth()
            .background(if (active) Brush.horizontalGradient(listOf(accent.copy(alpha = 0.14f), Color.Transparent)) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)) )
            .clickable(onClick = onRowClick)
            .padding(start = (16 + depth.coerceAtMost(5) * 16).dp, top = 10.dp, end = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            if (hasChildren) {
                IconButton(onClick = onToggle, modifier = Modifier.size(30.dp)) {
                    Icon(
                        if (collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (collapsed) "展开子目录" else "折叠子目录",
                        tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Box(Modifier.size(if (active) 7.dp else 5.dp).clip(RoundedCornerShape(50))
                    .background(if (active) accent else MaterialTheme.colorScheme.outlineVariant))
            }
        }
        Spacer(Modifier.size(10.dp))
        Text(
            item.title,
            style = if (depth == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = if (hasChildren && depth == 0) FontWeight.SemiBold else null,
            color = if (active) accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
