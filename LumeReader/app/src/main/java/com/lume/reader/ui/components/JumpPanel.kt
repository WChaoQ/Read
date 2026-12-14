package com.lume.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lume.reader.vm.JumpMath
import com.lume.reader.vm.ReaderKind
import com.lume.reader.vm.ReaderState
import kotlin.math.roundToInt

/**
 * 屏幕下方的只读进度入口。整行只有一个明确的小点击区（不再是可整条拖动的滑块）：
 * 进度线本身只读、不接收拖动，跳转面板也必须点「跳转」确认才落位，
 * 因此即便位于握持区，手掌蹭过也不会改变阅读位置。
 */
@Composable
fun TopProgressRow(
    state: ReaderState,
    ink: Color,
    muted: Color,
    accent: Color,
    expanded: Boolean,
    continuous: Boolean = false,
    onClick: () -> Unit,
) {
    val progress = state.progress.coerceIn(0f, 1f)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${(progress * 100).roundToInt()}%",
            fontSize = 11.sp,
            color = muted,
            maxLines = 1,
        )
        Spacer(Modifier.width(10.dp))
        // 只读指示线：不接收任何拖动，纯粹显示当前进度
        Box(
            Modifier
                .weight(1f)
                .height(3.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.12f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            progressLabel(state, continuous),
            fontSize = 11.sp,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            Icons.Rounded.KeyboardArrowUp,
            contentDescription = if (expanded) "收起跳转面板" else "打开跳转面板",
            tint = if (expanded) accent else muted,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun progressLabel(state: ReaderState, continuous: Boolean): String = when (state.kind) {
    ReaderKind.PDF -> "${state.pageIndex + 1} / ${state.pageCount} 页"
    ReaderKind.EPUB -> {
        val pagePart = if (state.totalPages > 0) "${state.pageIndex + 1} / ${state.totalPages} 页 · " else ""
        "$pagePart${state.chapterIndex + 1} / ${state.chapterCount.coerceAtLeast(1)} 章"
    }
    ReaderKind.TEXT -> if (continuous) {
        "连续滚动"
    } else if (state.totalPages > 0) {
        "${state.pageIndex + 1} / ${state.totalPages} 页"
    } else {
        "${state.chapterCount} 个章节"
    }
}

/**
 * 在屏幕下方进度行上方展开的跳转面板。
 *
 * 与原来的底部滑块不同：拖动与输入只更新预览，位置不会立刻改变；
 * 只有点「跳转」才真正落位，因此不会因误触而跳页。
 */
@Composable
fun JumpPanel(
    state: ReaderState,
    ink: Color,
    muted: Color,
    accent: Color,
    surface: Color,
    border: Color,
    paperBg: Color,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit,
) {
    val total = JumpMath.total(state)
    val unit = JumpMath.unit(state.kind)
    // 输入框是唯一数据源：拖动滑块时把比例量化成页码/章号写回文本，
    // 确认时按整页/整章精确跳转，两者始终一致，不会出现一页误差。
    // key 绑定「当前位置 + 总量」：重新打开面板（或排版完成总量变化）时回到真实进度，
    // 而拖动期间这些 key 不变，输入不会被中途重置。
    var numberText by remember(JumpMath.currentNumber(state), total, state.kind) {
        mutableStateOf(JumpMath.currentNumber(state).toString())
    }
    val number = numberText.toIntOrNull()?.coerceIn(1, total)
    val draftRatio = number?.let { JumpMath.numberToRatio(it, total, state.kind) } ?: 0f

    fun jump(n: Int) {
        onJump(n)
        onDismiss()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(surface)
            .border(1.dp, border, RoundedCornerShape(24.dp))
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.MyLocation,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                "跳转进度",
                color = ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (number != null) "第 $number $unit" else "—",
                color = ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "/ 共 $total $unit",
                color = muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${(draftRatio * 100).roundToInt()}%",
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }

        Slider(
            value = draftRatio,
            // 只更新预览：松手不跳页，必须点「跳转」才生效
            onValueChange = { numberText = JumpMath.ratioToNumber(it, total, state.kind).toString() },
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = ink.copy(alpha = 0.14f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = numberText,
                onValueChange = { s -> numberText = s.filter { it.isDigit() }.take(6) },
                label = { Text("指定$unit", fontSize = 12.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = border,
                    focusedLabelColor = accent,
                    unfocusedLabelColor = muted,
                    cursorColor = accent,
                    focusedTextColor = ink,
                    unfocusedTextColor = ink,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
                modifier = Modifier.width(116.dp),
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) {
                Text("取消", color = muted, fontSize = 13.sp)
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = { number?.let { jump(it) } },
                enabled = number != null,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = paperBg,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text("跳转", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

