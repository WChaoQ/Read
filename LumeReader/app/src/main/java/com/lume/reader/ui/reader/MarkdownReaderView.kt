package com.lume.reader.ui.reader

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.lume.reader.format.Block
import com.lume.reader.ui.TextReader
import com.lume.reader.vm.SeekTarget

/**
 * Markdown format renderer entry point.
 *
 * Markdown is always continuous-flow: no pagination, chapter-flip gestures,
 * page-number mode, or format-specific margin/line-height controls. The common
 * block layout engine is reused as an internal rendering primitive.
 */
@Composable
fun MarkdownReaderView(
    blocks: List<Block>,
    style: ReaderStyle,
    seek: SeekTarget?,
    anchor: String?,
    onSeekConsumed: () -> Unit,
    onAnchorConsumed: () -> Unit,
    onPosition: (Int, Int) -> Unit,
    onScrollSample: (Int, Int, Float) -> Unit,
    onTapCenter: () -> Unit,
    imageLoader: (String, Int) -> Bitmap?,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    TextReader(
        blocks = blocks,
        style = style,
        vertical = true,
        seek = seek,
        anchor = anchor,
        onSeekConsumed = onSeekConsumed,
        onAnchorConsumed = onAnchorConsumed,
        onPosition = onPosition,
        onScrollSample = onScrollSample,
        onTapCenter = onTapCenter,
        hasPrev = false,
        hasNext = false,
        onFlipPastStart = {},
        onFlipPastEnd = {},
        imageLoader = imageLoader,
        marginPxDp = 0,
        topInset = topInset,
    )
}
