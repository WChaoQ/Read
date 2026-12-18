package com.wchaoq.reader.ui
import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.wchaoq.reader.ReaderApp
import com.wchaoq.reader.format.Paper
import com.wchaoq.reader.ui.reader.EpubImageCache
import com.wchaoq.reader.ui.reader.EpubReaderView
import com.wchaoq.reader.ui.reader.ReaderStyle
import com.wchaoq.reader.ui.sheets.ReaderSettingsSheet
import com.wchaoq.reader.ui.sheets.TocSheet
import com.wchaoq.reader.vm.ReaderViewModel
import kotlinx.coroutines.delay

import android.app.Activity
import android.os.SystemClock
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.wchaoq.reader.ReaderApp
import com.wchaoq.reader.format.Paper
import com.wchaoq.reader.ui.reader.ChapterBridge
import com.wchaoq.reader.ui.reader.EpubImageCache
import com.wchaoq.reader.ui.reader.NativeReaderView
import com.wchaoq.reader.ui.reader.Page
import com.wchaoq.reader.ui.reader.EpubReaderView
import com.wchaoq.reader.ui.reader.ReaderStyle
import com.wchaoq.reader.format.Block
import com.wchaoq.reader.ui.reader.findPageByAnchor
import com.wchaoq.reader.ui.reader.relocateOnRelayout
import com.wchaoq.reader.ui.reader.rememberPages
import com.wchaoq.reader.ui.sheets.ReaderSettingsSheet
import com.wchaoq.reader.ui.sheets.TocSheet
import com.wchaoq.reader.vm.ReaderViewModel
import com.wchaoq.reader.vm.SeekTarget
import com.wchaoq.reader.vm.resolveFlowBlockFraction
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(vm: ReaderViewModel, onBack: () -> Unit, importedFonts: List<String> = emptyList(), onCustomFont: (String) -> Unit = {}) {
    val state = vm.state
    val settings = vm.settings
    val effectiveSettings = settings
    val systemDark = isSystemInDarkTheme()
    val paperSettings = effectiveSettings
    val paper = remember(paperSettings.paper, systemDark) { Paper.of(paperSettings, systemDark) }
    val paperColor = remember(paper.bg) { Color(AndroidColor.parseColor(paper.bg)) }
    val inkColor = remember(paper.fg) { Color(AndroidColor.parseColor(paper.fg)) }
    val accentColor = MaterialTheme.colorScheme.primary
    val mutedColor = remember(paper.muted) { Color(AndroidColor.parseColor(paper.muted)) }
    val surfaceColor = remember(paper.surface) { Color(AndroidColor.parseColor(paper.surface)) }
    val borderColor = remember(paper.border) { Color(AndroidColor.parseColor(paper.border)) }
    val appContext = LocalContext.current.applicationContext
    val style = remember(effectiveSettings, paper, effectiveSettings.customFont, appContext) {
        val family = (appContext as? ReaderApp)?.container?.fonts
            ?.typeface(effectiveSettings.customFont)?.let { FontFamily(it) }
        ReaderStyle(effectiveSettings, paper, family)
    }
    val imageCache = remember(vm) { EpubImageCache { path -> vm.imageBytes(path) } }
    DisposableEffect(appContext, imageCache) {
        val memoryCallbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            override fun onLowMemory() {
                imageCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
            }
            override fun onTrimMemory(level: Int) {
                imageCache.trimMemory(level)
            }
        }
        appContext.registerComponentCallbacks(memoryCallbacks)
        onDispose {
            appContext.unregisterComponentCallbacks(memoryCallbacks)
            imageCache.clear()
        }
    }

    // 稳定的回调引用：翻页 / 滚动只更新进度时，EpubBlockReader 的入参全部不变，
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
    // 固定引用，避免每次重组都产生新 lambda 传给阅读器
    val onToggleChrome: () -> Unit = remember {
        { chrome = !chrome }
    }

    val activity = LocalContext.current as? Activity
    val view = LocalView.current
    val tocShowing by rememberUpdatedState(showToc)
    val settingsShowing by rememberUpdatedState(showSettings)

    // 离开阅读界面时立即落盘进度，避免依赖防抖延迟
    DisposableEffect(vm) {
        onDispose {
            vm.persistNow()
            vm.releaseSession()
        }
    }

    // 同一进程内再次进入本书时恢复上次位置（ViewModel 被复用、定位请求已被消费的情况）
    LaunchedEffect(vm) { vm.ensureRestore() }

    // 不会出现「关掉面板后工具栏一直挂着不消失」。
    LaunchedEffect(chrome, state.loading) {
        if (chrome && !state.loading) {
            delay(3200)
            if (!tocShowing && !settingsShowing) chrome = false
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

    val book = state.book
    val chapterTitle = state.chapterTitles.getOrNull(state.chapterIndex)

    Box(Modifier.fillMaxSize().background(paperColor)) {
        when {
            state.loading -> LoadingView(accentColor, mutedColor)
            state.error != null -> ErrorView(state.error!!, inkColor, mutedColor, onBack)

            else -> {
                EpubReaderView(
                    blocks = vm.doc.blocks,
                    chapterStartIndices = vm.chapterStartBlockIndices,
                    activeChapterStart = vm.activeChapterStartBlock,
                    activeChapterEnd = vm.activeChapterEndBlock,
                    style = style,
                    vertical = settings.verticalScroll,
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
            }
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
                    subtitle = chapterTitle,
                    ink = inkColor,
                    muted = mutedColor,
                    accent = accentColor,
                    onBack = onBack,
                    onToc = { showToc = true },
                    onSettings = { showSettings = true },
                )
            }
        }

        AnimatedVisibility(
            visible = chrome,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(paperColor.copy(alpha = 0f), paperColor.copy(alpha = 0.94f), paperColor)))
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${(state.chapterIndex + 1).coerceAtLeast(1)}/${state.chapterCount.coerceAtLeast(1)}章",
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.width(1.dp).height(14.dp).background(borderColor))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        chapterTitle.orEmpty(),
                        color = mutedColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showToc) {
        TocSheet(
            toc = state.toc,
            currentChapter = state.chapterIndex,
            onSelect = { item ->
                vm.goToToc(item)
                showToc = false
                chrome = false
            },
            onDismiss = { showToc = false },
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(
            settings = settings,
            onDismiss = { showSettings = false },
            onFontSize = { v -> vm.updateSetting { it.setFontSize(v) } },
            onLineHeight = { v -> vm.updateSetting { it.setLineHeight(v) } },
            onMargin = { v -> vm.updateSetting { it.setMargin(v) } },
            onFontFamily = { v -> vm.updateSetting { it.setBuiltinFont(v) } },
            onPaper = { v -> vm.updateSetting { it.setPaper(v) } },
            onJustify = { v -> vm.updateSetting { it.setJustify(v) } },
            onVerticalScroll = { v ->
                if (v != settings.verticalScroll) {
                    // 先关闭设置面板，再切换布局；阅读器中的切换遮罩立即接管视觉反馈。
                    showSettings = false
                    vm.prepareModeSwitch(targetVertical = v)
                    vm.updateSetting { it.setVerticalScroll(v) }
                }
            },
            importedFonts = importedFonts,
            onCustomFont = onCustomFont,
        )
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String?,
    ink: Color,
    muted: Color,
    accent: Color,
    onBack: () -> Unit,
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
