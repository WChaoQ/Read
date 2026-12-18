package com.wchaoq.reader.ui.reader

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.wchaoq.reader.format.Block
import com.wchaoq.reader.ui.ReaderCoordinator
import com.wchaoq.reader.vm.SeekTarget

/**
 * EPUB format renderer entry point.
 * EPUB's chapter/pagination policy is kept here at the format boundary while the
 * low-level block layout engine remains an internal reusable core primitive.
 */
@Composable
fun EpubReaderView(
    blocks: List<Block>,
    chapterStartIndices: Set<Int> = emptySet(),
    activeChapterStart: Int = 0,
    activeChapterEnd: Int = blocks.size,
    style: ReaderStyle,
    vertical: Boolean,
    seek: SeekTarget?,
    anchor: String?,
    onSeekConsumed: () -> Unit,
    onAnchorConsumed: () -> Unit,
    onPosition: (Int, Int) -> Unit,
    onScrollSample: (Int, Int, Float) -> Unit,
    onTapCenter: () -> Unit,
    hasPrev: Boolean,
    hasNext: Boolean,
    onFlipPastStart: () -> Unit,
    onFlipPastEnd: () -> Unit,
    imageLoader: (String, Int) -> Bitmap?,
    marginPxDp: Int,
    topInset: Dp,
) {
    ReaderCoordinator(
        blocks = blocks,
        chapterStartIndices = chapterStartIndices,
        activeChapterStart = activeChapterStart,
        activeChapterEnd = activeChapterEnd,
        style = style,
        vertical = vertical,
        seek = seek,
        anchor = anchor,
        onSeekConsumed = onSeekConsumed,
        onAnchorConsumed = onAnchorConsumed,
        onPosition = onPosition,
        onScrollSample = onScrollSample,
        onTapCenter = onTapCenter,
        hasPrev = hasPrev,
        hasNext = hasNext,
        onFlipPastStart = onFlipPastStart,
        onFlipPastEnd = onFlipPastEnd,
        imageLoader = imageLoader,
        marginPxDp = marginPxDp,
        topInset = topInset,
    )
}
