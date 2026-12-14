package com.lume.reader.ui

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lume.reader.LumeApp
import com.lume.reader.data.BookFormat
import com.lume.reader.format.Paper
import com.lume.reader.ui.components.JumpPanel
import com.lume.reader.ui.components.TopProgressRow
import com.lume.reader.ui.reader.ChapterBridge
import com.lume.reader.ui.reader.EpubImageCache
import com.lume.reader.ui.reader.NativeReaderView
import com.lume.reader.ui.reader.Page
import com.lume.reader.ui.reader.PdfReaderView
import com.lume.reader.ui.reader.MarkdownReaderView
import com.lume.reader.ui.reader.MarkdownLayoutDefaults
import com.lume.reader.ui.reader.EpubReaderView
import com.lume.reader.ui.reader.ReaderStyle
import com.lume.reader.format.Block
import com.lume.reader.ui.reader.findPageByAnchor
import com.lume.reader.ui.reader.relocateOnRelayout
import com.lume.reader.ui.reader.rememberPages
import com.lume.reader.ui.sheets.ReaderSettingsSheet
import com.lume.reader.ui.sheets.PdfSettingsSheet
import com.lume.reader.ui.sheets.MarkdownSettingsSheet
import com.lume.reader.ui.sheets.TocSheet
import com.lume.reader.vm.ReaderKind
import com.lume.reader.vm.ReaderViewModel
import com.lume.reader.vm.SeekTarget
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(vm: ReaderViewModel, onBack: () -> Unit) {
    val state = vm.state
    val settings = vm.settings
    val markdownSettings = vm.markdownSettings
    val isMarkdown = state.book?.type == BookFormat.MD
    val effectiveSettings = remember(settings, markdownSettings, isMarkdown) {
        if (isMarkdown) settings.copy(
            fontSize = markdownSettings.fontSize,
            fontFamily = markdownSettings.fontFamily,
            customFont = markdownSettings.customFont,
            paper = markdownSettings.paper,
            lineHeight = MarkdownLayoutDefaults.lineHeightMultiplier,
            justify = true,
            margin = MarkdownLayoutDefaults.horizontalMarginDp,
            readMode = 1,
        ) else settings
    }
    val systemDark = isSystemInDarkTheme()
    val paperSettings = if (state.kind == ReaderKind.PDF) com.lume.reader.data.ReaderSettings() else effectiveSettings
    val paper = remember(paperSettings.paper, systemDark, state.kind) { Paper.of(paperSettings, systemDark) }
    val paperColor = remember(paper.bg) { Color(AndroidColor.parseColor(paper.bg)) }
    val inkColor = remember(paper.fg) { Color(AndroidColor.parseColor(paper.fg)) }
    val accentColor = remember(paper.accent) { Color(AndroidColor.parseColor(paper.accent)) }
    val mutedColor = remember(paper.muted) { Color(AndroidColor.parseColor(paper.muted)) }
    val surfaceColor = remember(paper.surface) { Color(AndroidColor.parseColor(paper.surface)) }
    val borderColor = remember(paper.border) { Color(AndroidColor.parseColor(paper.border)) }
    val appContext = LocalContext.current.applicationContext
    val style = remember(effectiveSettings, paper, effectiveSettings.customFont, appContext) {
        val family = (appContext as? LumeApp)?.container?.fonts
            ?.typeface(effectiveSettings.customFont)?.let { FontFamily(it) }
        ReaderStyle(effectiveSettings, paper, family)
    }
    val imageCache = remember(vm) { EpubImageCache { path -> vm.imageBytes(path) } }
    DisposableEffect(imageCache) {
        onDispose { imageCache.clear() }
    }

    // 稳定的回调引用：翻页 / 滚动只更新进度时，TextReader 的入参全部不变，
    // 整段阅读器可以跳过重组，只让顶栏与进度条刷新——滚动更稳、也更省电。
    val onSeekConsumed: () -> Unit = remember(vm) { { vm.consumeSeek() } }
    val onAnchorConsumed: () -> Unit = remember(vm) { { vm.consumeAnchor() } }
    val onPosition: (Int, Int) -> Unit = remember(vm) { { page, total -> vm.onPagePosition(page, total) } }
    val onScrollSample: (Int, Int, Float) -> Unit = remember(vm) {
        { block, offset, fraction -> vm.onScrollSample(block, offset, fraction) }
    }
    val onFlipStart: () -> Unit = remember(vm) { { vm.openAdjacentChapter(-1) } }
    val onFlipEnd: () -> Unit = remember(vm) { { vm.openAdjacentChapter(1) } }
    val imageLoader: (String, Int) -> Bitmap? = remember(imageCache) { { path, width -> imageCache.get(path, width) } }
    val onPdfProgress: (Int) -> Unit = remember(vm) { { page -> vm.onPdfProgress(page) } }

    // 冻结状态栏高度：呼出/隐藏工具栏时系统栏显隐不再改变排版区域，
    // 避免整页内容下沉、反复重新分页导致翻页/滚动失灵。
    val density = LocalDensity.current
    var frozenStatusBarPx by remember { mutableStateOf(0) }
    val statusBarTop = WindowInsets.statusBars.getTop(density)
    if (statusBarTop > frozenStatusBarPx) frozenStatusBarPx = statusBarTop
    val stableTop = with(density) { frozenStatusBarPx.toDp() }

    var chrome by remember { mutableStateOf(true) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    // 置顶跳转面板：默认收起，只有点顶部进度行才展开（避免误触）
    var jumpOpen by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    // 固定引用，避免每次重组都产生新 lambda 传给阅读器
    val onToggleChrome: () -> Unit = remember {
        { if (jumpOpen) jumpOpen = false else chrome = !chrome }
    }
    val jumpShowing = rememberUpdatedState(jumpOpen)

    val activity = LocalContext.current as? Activity
    val view = LocalView.current
    val tocShowing by rememberUpdatedState(showToc)
    val settingsShowing by rememberUpdatedState(showSettings)

    // 离开阅读界面时立即落盘进度，避免依赖防抖延迟
    DisposableEffect(vm) {
        onDispose { vm.persistNow() }
    }

    // 同一进程内再次进入本书时恢复上次位置（ViewModel 被复用、定位请求已被消费的情况）
    LaunchedEffect(vm) { vm.ensureRestore() }

    // jumpOpen 参与 key：面板展开期间不收起顶栏，关闭后重新计时自动隐藏，
    // 不会出现「关掉面板后工具栏一直挂着不消失」。
    LaunchedEffect(chrome, state.loading, jumpOpen) {
        if (chrome && !state.loading) {
            delay(3200)
            // 跳转面板展开时不自动收起工具栏，否则面板会连同顶栏一起消失
            if (!tocShowing && !settingsShowing && !jumpShowing.value) chrome = false
        }
    }

    DisposableEffect(chrome, paper) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            val dark = Paper.isDark(paper)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            if (chrome) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        // 显隐切换由上面的 effect 独占；这里不做恢复，避免每次收起工具栏都
        // 先 show 一下再 hide，造成状态栏闪烁。真正的离场恢复交给下面的生命周期 effect。
        onDispose { }
    }

    // 阅读器会在工具栏自动收起后隐藏整个 systemBars，且设置了「上滑才临时显示」的行为。
    // 这个隐藏是持久的窗口状态，不会因为界面切走而自动撤销：若在沉浸态按返回，
    // 书架就带着「已隐藏」的窗口，表现为状态栏有时不显示、顶栏贴到屏幕最上沿。
    // 用独立的、不随 chrome 变化的生命周期 effect，在离开阅读界面时无条件恢复系统栏，
    // 同时把行为改回默认，书架与后续页面不再受阅读器的沉浸设置影响。
    DisposableEffect(activity, view) {
        onDispose {
            val window = activity?.window ?: return@onDispose
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(settings.keepAwake) {
        val window = activity?.window
        if (settings.keepAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(1700)
            toast = null
        }
    }

    val book = state.book
    val chapterTitle = state.chapterTitles.getOrNull(state.chapterIndex)

    Box(Modifier.fillMaxSize().background(paperColor)) {
        when {
            state.loading -> LoadingView(accentColor, mutedColor)
            state.error != null -> ErrorView(state.error!!, inkColor, mutedColor, onBack)

            state.kind == ReaderKind.PDF -> {
                val pdf = vm.pdf
                if (pdf != null) {
                    // PDF 为固定页排版，全屏铺满：不再预留状态栏内边距，避免页外空白
                    PdfReaderView(
                        pdf = pdf,
                        colors = paper,
                        initialPage = state.pageIndex,
                        initialScrollFraction = state.restoreScrollFraction,
                        commands = vm.commands,
                        onPageChanged = onPdfProgress,
                        onScrollSample = onScrollSample,
                        onTap = onToggleChrome,
                        horizontal = vm.pdfSettings.scrollDirection == 0,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            else -> {
                if (isMarkdown) {
                    MarkdownReaderView(
                        blocks = vm.doc.blocks,
                        style = style,
                        seek = vm.seekRequest,
                        anchor = vm.anchorRequest,
                        onSeekConsumed = onSeekConsumed,
                        onAnchorConsumed = onAnchorConsumed,
                        onPosition = onPosition,
                        onScrollSample = onScrollSample,
                        onTapCenter = onToggleChrome,
                        imageLoader = imageLoader,
                        topInset = stableTop,
                    )
                } else if (state.kind == ReaderKind.EPUB) {
                    EpubReaderView(
                        blocks = vm.doc.blocks,
                        style = style,
                        vertical = settings.readMode == 1,
                        seek = vm.seekRequest,
                        anchor = vm.anchorRequest,
                        onSeekConsumed = onSeekConsumed,
                        onAnchorConsumed = onAnchorConsumed,
                        onPosition = onPosition,
                        onScrollSample = onScrollSample,
                        onTapCenter = onToggleChrome,
                        hasPrev = state.chapterIndex > 0,
                        hasNext = state.chapterIndex < state.chapterCount - 1,
                        onFlipPastStart = onFlipStart,
                        onFlipPastEnd = onFlipEnd,
                        imageLoader = imageLoader,
                        marginPxDp = settings.margin,
                        topInset = stableTop,
                    )
                } else {
                    TextReader(
                        blocks = vm.doc.blocks,
                        style = style,
                        vertical = settings.readMode == 1,
                        seek = vm.seekRequest,
                        anchor = vm.anchorRequest,
                        onSeekConsumed = onSeekConsumed,
                        onAnchorConsumed = onAnchorConsumed,
                        onPosition = onPosition,
                        onScrollSample = onScrollSample,
                        onTapCenter = onToggleChrome,
                        hasPrev = false,
                        hasNext = false,
                        onFlipPastStart = {},
                        onFlipPastEnd = {},
                        imageLoader = imageLoader,
                        marginPxDp = settings.margin,
                        topInset = stableTop,
                    )
                }
            }
        }

        // 跳转面板展开时拦截阅读区触摸：点击只关闭面板，不会翻页、也不会改动进度。
        // 放在顶栏与底部栏之前绘制，两者仍在其上层可正常点击。
        if (jumpOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { jumpOpen = false }
            )
        }

        // 顶栏只保留标题与操作按钮，不再承载进度控件
        AnimatedVisibility(
            visible = chrome,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(paperColor, paperColor.copy(alpha = 0.93f), paperColor.copy(alpha = 0f))
                        )
                    )
                    .padding(bottom = 20.dp)
            ) {
                ReaderTopBar(
                    title = book?.title.orEmpty(),
                    subtitle = if (state.kind == ReaderKind.EPUB) chapterTitle else book?.type?.label,
                    ink = inkColor,
                    muted = mutedColor,
                    accent = accentColor,
                    bookmarked = vm.isBookmarked(),
                    onBack = onBack,
                    onBookmark = {
                        vm.toggleBookmark { added -> toast = if (added) "已添加书签" else "已移除书签" }
                    },
                    onToc = { jumpOpen = false; showToc = true },
                    onSettings = { jumpOpen = false; showSettings = true },
                )
            }
        }

        // 屏幕下方：只读进度线 + 在其上方从底部展开的跳转面板。
        // 面板内拖动/输入只预览、点「跳转」才落位，因此放回握持区也不会误触跳页。
        AnimatedVisibility(
            visible = chrome,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(paperColor.copy(alpha = 0f), paperColor.copy(alpha = 0.93f), paperColor)
                        )
                    )
                    .navigationBarsPadding()
            ) {
                AnimatedVisibility(
                    visible = jumpOpen,
                    enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                ) {
                    JumpPanel(
                        state = state,
                        ink = inkColor,
                        muted = mutedColor,
                        accent = accentColor,
                        surface = surfaceColor,
                        border = borderColor,
                        paperBg = paperColor,
                        onDismiss = { jumpOpen = false },
                        onJump = { number ->
                            vm.jumpToNumber(number)
                            chrome = false
                        },
                    )
                }
                TopProgressRow(
                    state = state,
                    ink = inkColor,
                    muted = mutedColor,
                    accent = accentColor,
                    expanded = jumpOpen,
                    continuous = if (state.kind == ReaderKind.PDF) vm.pdfSettings.scrollDirection == 1 else isMarkdown || settings.readMode == 1,
                    onClick = { chrome = true; jumpOpen = true },
                )
            }
        }

        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                // 底部已有进度行，提示条上移避免与之重叠
                .padding(bottom = 68.dp),
        ) {
            Text(
                text = toast.orEmpty(),
                color = paperColor,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(inkColor.copy(alpha = 0.90f))
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }

    if (showToc) {
        TocSheet(
            toc = state.toc,
            currentChapter = state.chapterIndex,
            currentPage = state.pageIndex,
            kind = state.kind,
            bookmarks = book?.bookmarks.orEmpty(),
            onSelect = { item ->
                vm.goToToc(item)
                showToc = false
                chrome = false
            },
            onSelectBookmark = { mark ->
                vm.openBookmark(mark)
                showToc = false
                chrome = false
            },
            onDeleteBookmark = { mark -> vm.removeBookmark(mark) },
            onDismiss = { showToc = false },
        )
    }

    if (showSettings) {
        when {
            state.kind == ReaderKind.PDF -> PdfSettingsSheet(
                settings = vm.pdfSettings,
                onDirection = { v -> vm.updatePdfSetting { it.setPdfScrollDirection(v) } },
                onDismiss = { showSettings = false },
            )
            isMarkdown -> MarkdownSettingsSheet(
                settings = effectiveSettings,
                importedFonts = vm.importedFonts,
                onDismiss = { showSettings = false },
                onFontSize = { v -> vm.updateMarkdownSetting { it.setMarkdownFontSize(v) } },
                onFontFamily = { v -> vm.updateMarkdownSetting { it.setMarkdownBuiltinFont(v) } },
                onPaper = { v -> vm.updateMarkdownSetting { it.setMarkdownPaper(v) } },
                onKeepAwake = { v -> vm.updateSetting { it.setKeepAwake(v) } },
                onSelectFont = { name -> vm.selectMarkdownFont(name) },
                onImportFont = { uri, cb -> vm.importFont(uri, cb) },
                onDeleteFont = { name -> vm.deleteFont(name) },
            )
            else -> ReaderSettingsSheet(
                settings = settings,
                importedFonts = vm.importedFonts,
                onDismiss = { showSettings = false },
                onFontSize = { v -> vm.updateSetting { it.setFontSize(v) } },
                onLineHeight = { v -> vm.updateSetting { it.setLineHeight(v) } },
                onMargin = { v -> vm.updateSetting { it.setMargin(v) } },
                onFontFamily = { v -> vm.updateSetting { it.setBuiltinFont(v) } },
                onReadMode = { v -> vm.updateSetting { it.setReadMode(v) } },
                onPaper = { v -> vm.updateSetting { it.setPaper(v) } },
                onJustify = { v -> vm.updateSetting { it.setJustify(v) } },
                onKeepAwake = { v -> vm.updateSetting { it.setKeepAwake(v) } },
                onSelectFont = { name -> vm.selectFont(name) },
                onImportFont = { uri, cb -> vm.importFont(uri, cb) },
                onDeleteFont = { name -> vm.deleteFont(name) },
            )
        }
    }
}

/**
 * 章间续翻的瞬时信息。刻意不用 Compose State：只在手势事件与副作用之间传递，
 * 写入不会触发重组，避免切章前把衔接页提前插进上一章的列表里。
 */
private class FlipRef(var forward: Boolean = false, var bridge: ChapterBridge? = null)
private class BridgeHolder(var value: ChapterBridge? = null)

/**
 * 当前页号。刻意不用 Compose State：只服务于点击事件回调，
 * 翻页时写它不会触发阅读器重组，滑动手感更稳、也更省电。
 */
private class PageMemo {
    var index: Int = 0
}

/**
 * 样式重排（字号 / 行距 / 边距 / 字体 / 对齐）时用于「停在同一行」的位置快照。
 *
 * 全部是普通字段而非 Compose State：高频滚动采样每帧写入都不会引起重组。
 * [pages] 记录这份位置对应哪一版分页结果；章节不变但分页结果被替换，就说明
 * 发生了重排，需要用 [blockIndex] / [offset] 这个与排版无关的内容锚点重新找到
 * 目标页，并用 [fraction] 还原页内已滚出的比例（旧实现把它清零，正是偏移主因）。
 */
private class RelayoutMemo {
    var pages: List<Page>? = null
    var chapterId: Int = -1
    var hasPosition = false
    var blockIndex: Int = -1
    var offset: Int = 0
    var fraction: Float = 0f
    /** 定位进行中冻结采样：避免「新分页 + 旧列表索引」产生错误锚点污染落盘进度。 */
    var suppress = false
    var version = 0
    var targetPage: Int? = null
    var targetFraction = 0f
}

@Composable
internal fun TextReader(
    blocks: List<Block>,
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
    val density = LocalDensity.current
    val marginPx = with(density) { marginPxDp.dp.roundToPx() }
    val vPad = with(density) { 10.dp.roundToPx() }
    var pageTarget by remember { mutableStateOf<Int?>(null) }
    // 恢复位置时首个可见项已滚出的比例；只在定位请求时变化，不高频
    var targetScrollFraction by remember { mutableStateOf(0f) }
    val memo = remember { PageMemo() }
    val relayout = remember { RelayoutMemo() }
    val flipRef = remember { FlipRef() }
    val bridgeHolder = remember { BridgeHolder() }

    // topInset 是冻结后的系统栏高度，呼出/隐藏菜单时排版区域保持不变
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = topInset)) {
        val widthPx = (constraints.maxWidth - marginPx * 2).coerceAtLeast(1)
        val heightPx = (constraints.maxHeight - vPad * 2 - with(density) { 2.dp.roundToPx() }).coerceAtLeast(1)
        val snapshot by rememberPages(blocks, style, widthPx, heightPx, enabled = !vertical)
        val pages = snapshot.pages
        // 渲染始终使用快照自带的块，与页一一对应，切章时不会出现「新块 + 旧页」残留帧
        val shownBlocks = snapshot.blocks
        val ready = snapshot.complete
        // 快照是否已追上当前章节：切章排版期间显示的仍是上一章，
        // 此时绝不能拿新章的定位请求去移动旧章阅读器（这正是「跳变」的来源之一）
        val snapshotCurrent = shownBlocks === blocks

        // ---- 样式重排保持位置 ----
        // 刻意放在组合阶段同步执行：它一定早于子组合（LazyColumn / Pager）里
        // 采样用的 LaunchedEffect 启动，因此能在「新分页 + 旧列表索引」的第一帧
        // 错误采样到达之前就冻结位置快照。全部写普通字段，不写 Compose State。
        if (ready && snapshotCurrent && pages.isNotEmpty()) {
            val prevPages = relayout.pages
            if (relayout.chapterId != snapshot.chapterId) {
                // 切章 / 首次进入：旧位置对新章无效，交给 seek 与衔接页定位
                relayout.chapterId = snapshot.chapterId
                relayout.hasPosition = false
                relayout.blockIndex = -1
                relayout.suppress = false
                relayout.targetPage = null
            } else if (seek == null && anchor == null && relayout.hasPosition &&
                prevPages !== pages && relayout.blockIndex >= 0
            ) {
                // 同一章内分页结果被替换 = 字号 / 行距 / 边距等样式改变。
                // 用重排前记录的内容锚点找回同一行，并原样还原页内比例。
                val relocated = relocateOnRelayout(
                    pages, relayout.blockIndex, relayout.offset, relayout.fraction
                )
                if (relocated != null) {
                    relayout.suppress = true
                    relayout.targetPage = relocated.first
                    relayout.targetFraction = relocated.second
                    relayout.version++
                }
            }
            relayout.pages = pages
        }

        // 切章瞬间：把续翻手势捕获到的「旧章末尾画面」交给新章列表复现。
        // 仅「连续滚动 + 向后续翻」启用；目录/书签跳章仍直接落到目标位置。
        LaunchedEffect(blocks) {
            bridgeHolder.value = if (vertical && flipRef.forward) flipRef.bridge else null
            flipRef.forward = false
            flipRef.bridge = null
            // 上一章的行内样式缓存不会再用到，主动释放，长时阅读内存保持平稳
            style.clearChapterCaches()
            // 清掉上一章的定位状态（页码 / 待执行的定位请求）
            memo.index = 0
            pageTarget = null
            // 新章开始：清空重排位置快照，避免拿上一章的锚点去定位新章
            relayout.hasPosition = false
            relayout.blockIndex = -1
            relayout.suppress = false
            relayout.targetPage = null
        }

        // 目录锚点跳转
        LaunchedEffect(anchor, ready, pages.size, snapshotCurrent) {
            if (!ready || !snapshotCurrent || pages.isEmpty()) return@LaunchedEffect
            val key = anchor ?: return@LaunchedEffect
            onAnchorConsumed()
            val blockIndex = blocks.indexOfFirst { it.anchor == key }
            if (blockIndex < 0) return@LaunchedEffect
            val index = pages.indexOfFirst { p -> p.slices.any { it.blockIndex >= blockIndex } }
            pageTarget = if (index >= 0) index else 0
        }

        // 重排后在新的分页结果上落位：目标页与页内比例都由组合阶段算好，
        // 这里只负责写入 State（composition 之后写 State 才安全）。
        LaunchedEffect(relayout.version) {
            val target = relayout.targetPage ?: return@LaunchedEffect
            relayout.targetPage = null
            pageTarget = target
            targetScrollFraction = relayout.targetFraction
            // 兜底解冻：极端情况下 targetPage 未被消费也不能让采样永久冻结，
            // 否则退出时会落盘到过期的锚点。正常路径由 onTargetConsumed 立即解冻。
            delay(600)
            relayout.suppress = false
        }

        // 首次打开 / 切章 / 进度条拖动：等本章快照完整到达后再定位。
        // 优先用持久化的内容锚点（与本次分页页数无关），失效时才回退到页比例。
        // key 用 pages 引用而不是 pages.size：新分页的页数恰好与旧版相同时
        // 也必须重新触发定位，否则 seek 会被漏掉（旧实现在这里丢过位置）。
        LaunchedEffect(seek, ready, pages, snapshot.chapterId) {
            if (!ready || !snapshotCurrent || pages.isEmpty()) return@LaunchedEffect
            val target = seek ?: return@LaunchedEffect
            onSeekConsumed()
            // 向后续翻时衔接页已把列表停在切章前的画面，不能再跳到新章第 0 页
            if (bridgeHolder.value != null && target.ratio <= 0.001f) return@LaunchedEffect
            val byAnchor = findPageByAnchor(pages, target.anchorBlock, target.anchorOffset)
            pageTarget = if (byAnchor >= 0) {
                byAnchor
            } else {
                (target.ratio.coerceIn(0f, 1f) * (pages.size - 1).coerceAtLeast(0)).roundToInt()
            }
            targetScrollFraction = target.scrollFraction
        }

        // 阅读器实例创建时的起始页：切章瞬间直接落到目标页
        // （下一章开头 / 上一章末页），不再先显示第 0 页再动画跳过去
        val initialPage = remember(snapshot.chapterId, vertical, pages) {
            val target = seek
            when {
                target != null -> {
                    val byAnchor = findPageByAnchor(pages, target.anchorBlock, target.anchorOffset)
                    byAnchor.takeIf { it >= 0 }
                        ?: (target.ratio.coerceIn(0f, 1f) * (pages.size - 1).coerceAtLeast(0)).roundToInt()
                }
                relayout.hasPosition && relayout.blockIndex >= 0 -> {
                    if (vertical) relayout.blockIndex
                    else findPageByAnchor(pages, relayout.blockIndex, relayout.offset).coerceAtLeast(0)
                }
                else -> 0
            }
        }

        if (pages.isEmpty() && shownBlocks.isEmpty()) {
            // 首次打开，尚无任何章节快照
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在打开…", fontSize = 13.sp, color = style.muted)
            }
            return@BoxWithConstraints
        }
        if (pages.isEmpty() && snapshotCurrent) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("本章内容为空或排版失败", fontSize = 13.sp, color = style.muted)
            }
            return@BoxWithConstraints
        }

        // chapterId 仅在切换章节时变化：阅读器状态随章重建并一次定位到位；
        // 调整字号/行距不改变它，滚动位置得以保留
        key(snapshot.chapterId, vertical) {
            // 只在章节重建时取出衔接页；调字号/行距不重算，滚动位置得以保留
            val activeBridge = remember(snapshot.chapterId) { bridgeHolder.value }
            NativeReaderView(
                blocks = shownBlocks,
                pages = pages,
                style = style,
                pageHeightPx = heightPx,
                pageWidthPx = widthPx,
                marginPx = marginPx,
                initialPage = initialPage,
                targetScrollFraction = targetScrollFraction,
                targetPage = pageTarget,
                onTargetConsumed = {
                    pageTarget = null
                    relayout.suppress = false
                },
                onPageChanged = { page, total ->
                    memo.index = page
                    onPosition(page, total)
                },
                onScrollSample = { b, o, f ->
                    // 定位进行中不上报：此时列表还停在旧索引，用新分页算出的锚点是错的，
                    // 既会污染重排位置快照，也会把错误的锚点写进退出时落盘的进度。
                    if (!relayout.suppress) {
                        relayout.blockIndex = b
                        relayout.offset = o
                        relayout.fraction = f
                        relayout.hasPosition = b >= 0
                        onScrollSample(b, o, f)
                    }
                },
                onTap = { x, _ ->
                    when {
                        // 连续滚动模式：点击只呼出/隐藏菜单，前进后退全靠滑动
                        vertical -> onTapCenter()
                        // 翻页模式：左右分区点击翻页；已在章首/章尾时顺延切换章节
                        x < 0.3f -> if (memo.index > 0) pageTarget = memo.index - 1 else onFlipPastStart()
                        x > 0.7f -> {
                            val last = (pages.size - 1).coerceAtLeast(0)
                            if (memo.index < last) pageTarget = memo.index + 1 else onFlipPastEnd()
                        }
                        else -> onTapCenter()
                    }
                },
                imageLoader = imageLoader,
                vertical = vertical,
                ready = ready,
                hasPrev = hasPrev,
                hasNext = hasNext,
                onFlipPastStart = onFlipPastStart,
                onFlipPastEnd = onFlipPastEnd,
                bridge = activeBridge,
                onBoundaryFlip = { forward, carry ->
                    flipRef.forward = forward
                    flipRef.bridge = carry
                },
                modifier = Modifier.fillMaxSize().padding(vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String?,
    ink: Color,
    muted: Color,
    accent: Color,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onBookmark: () -> Unit,
    onToc: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 2.dp, end = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = ink)
        }
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Text(
                title,
                color = ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onBookmark) {
            Icon(
                if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription = "书签",
                tint = if (bookmarked) accent else ink,
            )
        }
        IconButton(onClick = onToc) {
            Icon(Icons.AutoMirrored.Rounded.Toc, contentDescription = "目录", tint = ink)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.FormatSize, contentDescription = "阅读设置", tint = ink)
        }
    }
}

@Composable
private fun LoadingView(accent: Color, muted: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(16.dp))
            Text("正在排版…", fontSize = 13.sp, color = muted)
        }
    }
}

@Composable
private fun ErrorView(message: String, ink: Color, muted: Color, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 36.dp),
        ) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = muted,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(message, color = ink, fontSize = 15.sp)
            Spacer(Modifier.height(18.dp))
            TextButton(onClick = onBack, shape = CircleShape) {
                Text("返回书库", modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}
