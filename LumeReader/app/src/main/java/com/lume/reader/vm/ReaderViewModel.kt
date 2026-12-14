package com.lume.reader.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.lume.reader.data.Book
import com.lume.reader.data.BookFormat
import com.lume.reader.data.Bookmark
import com.lume.reader.data.FontStore
import com.lume.reader.data.LibraryRepository
import com.lume.reader.data.MarkdownSettings
import com.lume.reader.data.PdfSettings
import com.lume.reader.data.ReaderSettings
import com.lume.reader.data.SettingsRepository
import com.lume.reader.data.TocItem
import com.lume.reader.format.EpubBook
import com.lume.reader.format.MarkdownAstParser
import com.lume.reader.format.PdfBook
import com.lume.reader.format.RichDoc
import com.lume.reader.format.TxtParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ReaderKind { TEXT, EPUB, PDF }

/**
 * 落盘去重的键。旧的写法只比较「全书进度 + 章号」并加 0.0002 的模糊阈值：
 * EPUB 章节较多时，同一章里连翻几页全书进度变化都小于阈值，会被误判为「无变化」
 * 而整段跳过写盘，下次打开便回到更早的位置。这里改为结构化逐项比较，
 * 章内页号与锚点任一变化都要落盘，只有完全相同才跳过。
 */
private data class ProgressKey(
    val progress: Float,
    val chapterIndex: Int,
    val chapterRatio: Float,
    val pageIndex: Int,
    val totalPages: Int,
    val anchorBlock: Int,
    val anchorOffset: Int,
)

data class ReaderState(
    val book: Book? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val kind: ReaderKind = ReaderKind.TEXT,
    val toc: List<TocItem> = emptyList(),
    /** 章节标题表：目录改成树形后条目数不再等于章节数，标题栏与书签不能再查 toc。 */
    val chapterTitles: List<String> = emptyList(),
    /** 章节 / 页数总量，供翻章边界与底部「第 N / M 章」显示。 */
    val chapterCount: Int = 0,
    val chapterIndex: Int = 0,
    val pageCount: Int = 0,
    val totalPages: Int = 0,
    val pageIndex: Int = 0,
    val progress: Float = 0f,
    /** PDF 恢复时的页内滚动比例；文本类通过 [SeekTarget] 传递。 */
    val restoreScrollFraction: Float = 0f,
)

/**
 * 一次定位请求。[ratio] 是按页比例兜底，锚点与滚动比例用于精确复原上次退出位置：
 * 锚点与字号/行距/屏幕尺寸无关，即使重新分页导致总页数变化，也能回到原来那一行。
 */
data class SeekTarget(
    val ratio: Float,
    val anchorBlock: Int = -1,
    val anchorOffset: Int = 0,
    val scrollFraction: Float = 0f,
)

/** 仅 PDF 需要命令通道，文本类内容由预分页后的 Pager 自行管理。 */
sealed interface ReaderCommand {
    data class PdfPage(
        val page: Int,
        val scrollFraction: Float = 0f,
        val animated: Boolean = true,
    ) : ReaderCommand
}

class ReaderViewModel(
    private val repo: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    private val fonts: FontStore,
    private val bookId: String,
) : ViewModel() {

    /** 已导入的自定义字体文件名。 */
    var importedFonts by mutableStateOf(fonts.list())
        private set

    fun importFont(uri: Uri, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val name = fonts.import(uri)
            if (name != null) importedFonts = fonts.list()
            onResult(name)
        }
    }

    fun deleteFont(name: String) {
        viewModelScope.launch {
            if (settings.customFont == name) settingsRepo.setCustomFont(null)
            if (markdownSettings.customFont == name) settingsRepo.setMarkdownCustomFont(null)
            fonts.delete(name)
            importedFonts = fonts.list()
        }
    }

    fun selectFont(name: String?) {
        viewModelScope.launch {
            // 字体文件解析可能明显慢于一次 Compose 帧；先在 IO 线程预热缓存，
            // 再更新设置，避免首次切换自定义字体时卡住阅读界面。
            if (name != null) withContext(Dispatchers.IO) { fonts.typeface(name) }
            settingsRepo.setCustomFont(name)
        }
    }

    var state by mutableStateOf(ReaderState())
        private set

    var settings by mutableStateOf(ReaderSettings())
        private set

    var markdownSettings by mutableStateOf(MarkdownSettings())
        private set

    var pdfSettings by mutableStateOf(PdfSettings())
        private set

    /** 当前章节的结构化内容；UI 依据它做预分页。 */
    var doc by mutableStateOf(RichDoc())
        private set

    /** 跳转 / 恢复位置的请求，UI 消费后置空。 */
    var seekRequest by mutableStateOf<SeekTarget?>(null)
        private set

    /** 打开展开后的目录锚点跳转请求。 */
    var anchorRequest by mutableStateOf<String?>(null)
        private set

    var pdf: PdfBook? = null
        private set

    val commands = MutableSharedFlow<ReaderCommand>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private var epub: EpubBook? = null
    private var pendingRestoreChapter: Int = -1
    private var pendingRestoreRatio: Float = 0f
    private var pendingRestoreAnchorBlock: Int = -1
    private var pendingRestoreAnchorOffset: Int = 0
    private var pendingRestoreScrollFraction: Float = 0f
    private var lastChapterRatio: Float = 0f

    /**
     * 精确位置的实时采样值。滚动时由 UI 高频更新，但刻意不放入 Compose State：
     * 每帧写这三个字段不会触发任何重组，写盘瞬间读取即可得到当前页内偏移。
     */
    @Volatile private var lastAnchorBlock = -1
    @Volatile private var lastAnchorOffset = 0
    @Volatile private var lastScrollFraction = 0f

    private var loadJob: Job? = null
    private var persistJob: Job? = null
    /** 最近一次落盘的完整位置键，只有值完全相同才跳过写盘。 */
    private var lastPersistedKey: ProgressKey? = null
    /** 设置首个值已写入 [settings] 的信号，供 load 挂起等待而非轮询。 */
    private val settingsReady = CompletableDeferred<Unit>()

    init {
        viewModelScope.launch {
            // distinctUntilChanged：DataStore 会把相同值再发射一次，重复赋值会
            // 触发整章重排（style 是 ReaderSettings 的 remember key），白白耗电。
            settingsRepo.settings.distinctUntilChanged().collectLatest { s ->
                settings = s
                if (!settingsReady.isCompleted) settingsReady.complete(Unit)
            }
        }
        viewModelScope.launch { markdownSettingsFlow() }
        viewModelScope.launch { pdfSettingsFlow() }
        loadJob = viewModelScope.launch { load() }
    }

    private suspend fun markdownSettingsFlow() {
        settingsRepo.markdownSettings.collectLatest { markdownSettings = it }
    }

    private suspend fun pdfSettingsFlow() {
        settingsRepo.pdfSettings.collectLatest { pdfSettings = it }
    }

    fun updateMarkdownSetting(block: suspend (SettingsRepository) -> Unit) {
        viewModelScope.launch { block(settingsRepo) }
    }

    fun updatePdfSetting(block: suspend (SettingsRepository) -> Unit) {
        viewModelScope.launch { block(settingsRepo) }
    }

    fun selectMarkdownFont(name: String?) {
        viewModelScope.launch {
            if (name != null) withContext(Dispatchers.IO) { fonts.typeface(name) }
            settingsRepo.setMarkdownCustomFont(name)
        }
    }

    // ------------------------------------------------------------------ 加载

    private suspend fun load() {
        try {
            val book = repo.snapshot().firstOrNull { it.id == bookId }
            if (book == null) {
                state = state.copy(loading = false, error = "书籍不存在或已被移除")
                return
            }
            state = state.copy(book = book)
            // 挂起等待设置的首个值已写入 settings，避免轮询唤醒。
            withTimeoutOrNull(600) { settingsReady.await() }

            when (book.type) {
                BookFormat.MD, BookFormat.TXT -> loadText(book)
                BookFormat.EPUB -> loadEpub(book)
                BookFormat.PDF -> loadPdf(book)
            }
            // 书籍已成功打开时，阅读历史写入失败不应覆盖正文并显示错误页。
            try {
                repo.markOpened(book.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 非关键元数据写入失败，后续进度保存仍会更新 lastOpenedAt。
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(loading = false, error = error.message?.takeIf { it.isNotBlank() } ?: "打开失败")
        }
    }

    private suspend fun loadText(book: Book) {
        val parsed = withContext(Dispatchers.IO) {
            // 流式解码：不再把整份文件读成字节数组再转字符串，降低打开大文本时的内存峰值
            val text = repo.readText(book)
                ?: error("无法读取源文件，可能已被移动或删除，请重新导入")
            if (book.type == BookFormat.MD) MarkdownAstParser.parse(text) else TxtParser.parse(text)
        }
        doc = parsed
        state = state.copy(
            kind = ReaderKind.TEXT,
            toc = parsed.toc,
            chapterTitles = emptyList(),
            chapterCount = parsed.toc.size,
            loading = false,
            progress = book.progress,
            book = book,
            chapterIndex = 0,
        )
        // 用持久化的内容锚点恢复：与本次分页的页数、字号、屏幕尺寸无关
        lastAnchorBlock = book.anchorBlock
        lastAnchorOffset = book.anchorOffset
        lastScrollFraction = book.scrollFraction
        seekRequest = SeekTarget(book.progress, book.anchorBlock, book.anchorOffset, book.scrollFraction)
    }

    private suspend fun loadEpub(book: Book) {
        val bookFile = withContext(Dispatchers.IO) {
            val pfd = repo.openPfd(book) ?: error("无法读取源文件，可能已被移动或删除，请重新导入")
            EpubBook.open(pfd)
        }
        epub = bookFile
        // 优先用带层级的 nav/NCX 目录；解析不出有效目录时回退到「每章一条」的平铺目录
        val fallback = bookFile.chapters.mapIndexed { index, chapter ->
            TocItem(title = chapter.title, level = 0, anchor = "ch$index", chapterIndex = index)
        }
        val toc = bookFile.tocItems.ifEmpty { fallback }
        val index = book.chapterIndex.coerceIn(0, (bookFile.chapters.size - 1).coerceAtLeast(0))
        state = state.copy(
            kind = ReaderKind.EPUB,
            toc = toc,
            chapterTitles = bookFile.chapters.map { it.title },
            chapterCount = bookFile.chapters.size,
            chapterIndex = index,
            loading = false,
            book = book,
            progress = book.progress,
        )
        lastAnchorBlock = book.anchorBlock
        lastAnchorOffset = book.anchorOffset
        lastScrollFraction = book.scrollFraction
        pendingRestoreChapter = index
        pendingRestoreRatio = book.chapterProgress
        pendingRestoreAnchorBlock = book.anchorBlock
        pendingRestoreAnchorOffset = book.anchorOffset
        pendingRestoreScrollFraction = book.scrollFraction
        openChapter(index, restore = true)
    }

    private suspend fun loadPdf(book: Book) {
        val pfd = withContext(Dispatchers.IO) {
            repo.openPfd(book) ?: error("无法读取源文件，可能已被移动或删除，请重新导入")
        }
        val doc = withContext(Dispatchers.IO) { PdfBook.open(pfd) }
        pdf = doc
        val page = (book.progress * doc.pageCount).roundToInt().coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
        // PDF 没有内嵌目录，按页给出导航条目（chapterIndex 即页码），不要再显示空的「页码 · 0」
        val pageToc = (0 until doc.pageCount).map { i ->
            TocItem(title = "第 ${i + 1} 页", level = 0, anchor = "pdf$i", chapterIndex = i)
        }
        state = state.copy(
            kind = ReaderKind.PDF,
            toc = pageToc,
            chapterCount = doc.pageCount,
            pageCount = doc.pageCount,
            totalPages = doc.pageCount,
            pageIndex = page,
            loading = false,
            book = book,
            progress = if (doc.pageCount == 0) 0f else page.toFloat() / doc.pageCount,
            restoreScrollFraction = book.scrollFraction,
        )
        lastAnchorBlock = -1
        lastAnchorOffset = 0
        lastScrollFraction = book.scrollFraction
        commands.tryEmit(ReaderCommand.PdfPage(page, book.scrollFraction, animated = false))
    }

    // ------------------------------------------------------------------ 章节

    private var openingChapter = -1
    /** 新的章节请求会取消旧请求，避免快速连续点目录时旧章节晚到并覆盖新状态。 */
    private var chapterJob: Job? = null
    /** 只保留最近一次章节附近的预取任务，避免快速翻章时堆积后台解压。 */
    private var prefetchJob: Job? = null

    /**
     * 打开章节。EPUB 的 spine 里常有内容为空的项（封面、分隔页），
     * 解析为空块时按 [scanDirection] 顺延跳过（最多 4 个），避免「翻到下一章」变成报错页。
     */
    fun openChapter(index: Int, restore: Boolean = false, scanDirection: Int = 1, anchorId: String? = null) {
        val book = epub ?: return
        if (index !in book.chapters.indices) return
        if (openingChapter == index) return
        chapterJob?.cancel()
        prefetchJob?.cancel()
        openingChapter = index
        chapterJob = viewModelScope.launch {
            var target = index
            var blocks: List<com.lume.reader.format.Block> = emptyList()
            try {
                var hops = 0
                while (hops <= 4) {
                    val b = try {
                        withContext(Dispatchers.IO) { book.chapterBlocks(target) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList()
                    }
                    if (b.isNotEmpty()) {
                        blocks = b
                        break
                    }
                    val next = target + if (scanDirection >= 0) 1 else -1
                    if (next !in book.chapters.indices) {
                        blocks = b
                        break
                    }
                    target = next
                    hops++
                }
                if (blocks.isEmpty()) {
                    state = state.copy(loading = false, error = "章节内容读取失败")
                    return@launch
                }
                val restoring = restore && pendingRestoreChapter == index
                // 目录里的 #fragment 直接换算成内容块锚点（与字号、页数无关）：
                // 点「1.2 小节」落在小节标题，而不是一律跳到章节开头。
                val located = anchorId?.let { id -> blocks.indexOfFirst { it.anchor == id } } ?: -1
                val ratio = if (located >= 0) 0f else if (restoring) pendingRestoreRatio else 0f
                val anchorBlock = if (located >= 0) located else if (restoring) pendingRestoreAnchorBlock else -1
                val anchorOffset = if (located >= 0) 0 else if (restoring) pendingRestoreAnchorOffset else 0
                val scrollFraction = if (located >= 0) 0f else if (restoring) pendingRestoreScrollFraction else 0f
                // 恢复参数只消费一次：之后的目录/续翻切章不会再带上旧书的锚点
                pendingRestoreChapter = -1
                pendingRestoreAnchorBlock = -1
                pendingRestoreAnchorOffset = 0
                pendingRestoreScrollFraction = 0f
                lastChapterRatio = ratio
                lastAnchorBlock = anchorBlock
                lastAnchorOffset = anchorOffset
                lastScrollFraction = scrollFraction
                doc = RichDoc(blocks = blocks, title = book.chapters[target].title)
                state = state.copy(
                    chapterIndex = target,
                    // 清空旧章页码：否则新章恰好也停在第 0 页、页数又相同时，
                    // onPagePosition 会误判「位置没变」而跳过进度更新
                    pageIndex = 0,
                    totalPages = 0,
                    progress = ((target + ratio) / book.chapters.size).coerceIn(0f, 1f),
                )
                seekRequest = SeekTarget(ratio, anchorBlock, anchorOffset, scrollFraction)
                persistSoon()
            } finally {
                if (openingChapter == index) openingChapter = -1
            }
            // 只预取下一章，并在用户停顿后才开始：减少翻回章节时的无用解压与 CPU 唤醒。
            // EpubBook 自身仅保留 4 章 LRU，预取也不扩大缓存数量。
            prefetchJob = viewModelScope.launch(Dispatchers.IO) {
                val bookRef = epub ?: return@launch
                delay(350)
                val next = target + 1
                if (bookRef !== epub || next !in bookRef.chapters.indices) return@launch
                try {
                    bookRef.chapterBlocks(next)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 预取失败不影响当前阅读；用户真正打开该章时会显示具体错误。
                }
            }
        }
    }

    /**
     * 章间续翻：在章尾继续翻 → 下一章；章首继续往回翻 → 上一章（落到其末页）。
     * 由阅读器在滑动/点击越过章节边界时调用。
     */
    fun openAdjacentChapter(delta: Int) {
        val book = epub ?: return
        val target = state.chapterIndex + delta
        if (target !in book.chapters.indices) return
        if (openingChapter == target) return
        pendingRestoreChapter = target
        pendingRestoreRatio = if (delta < 0) 1f else 0f
        pendingRestoreAnchorBlock = -1
        pendingRestoreAnchorOffset = 0
        pendingRestoreScrollFraction = 0f
        // 空章节按翻动方向顺延：向前翻跳过空章落到下一章，向后翻跳过空章落到上一章
        openChapter(target, restore = true, scanDirection = delta)
    }

    fun goToToc(item: TocItem) {
        when (state.kind) {
            ReaderKind.EPUB -> if (item.navigable) {
                openChapter(item.chapterIndex, anchorId = item.fragment.takeIf { it.isNotBlank() })
            }
            ReaderKind.TEXT -> anchorRequest = item.anchor
            // 页码可能相距很远，直接落位而不是长距离动画滚动
            ReaderKind.PDF -> commands.tryEmit(ReaderCommand.PdfPage(item.chapterIndex, animated = false))
        }
    }

    /** 书签跳转：一次到位（EPUB 直接落到目标章节与章内位置），避免先后两次跳转互相竞争。 */
    fun openBookmark(mark: Bookmark) {
        when (state.kind) {
            ReaderKind.PDF -> seekTo(mark.progress)
            ReaderKind.EPUB -> {
                val maxIndex = (epub?.chapters?.size ?: 1) - 1
                val index = mark.chapterIndex.coerceIn(0, maxIndex)
                pendingRestoreChapter = index
                pendingRestoreRatio = mark.chapterProgress.coerceIn(0f, 1f)
                pendingRestoreAnchorBlock = -1
                pendingRestoreAnchorOffset = 0
                pendingRestoreScrollFraction = 0f
                openChapter(index, restore = true)
            }
            ReaderKind.TEXT -> seekRequest = SeekTarget(mark.progress.coerceIn(0f, 1f))
        }
    }

    fun consumeAnchor(): String? {
        val a = anchorRequest
        anchorRequest = null
        return a
    }

    fun consumeSeek(): SeekTarget? {
        val v = seekRequest
        seekRequest = null
        return v
    }

    // ------------------------------------------------------------------ 进度

    /**
     * 同一进程内再次打开本书时恢复上次位置。
     * ViewModel 按 bookId 缓存在 Activity 级别，退出重进会被复用，
     * 此时的定位请求（seekRequest）早已被消费，需要重新下发。
     */
    fun ensureRestore() {
        // ReaderViewModel is Activity-scoped and may be reused after leaving a book.
        // A released session is reopened lazily instead of retaining one ZIP/PDF handle per book.
        if (state.book == null) {
            if (!state.loading && loadJob?.isActive != true) {
                state = ReaderState(loading = true)
                loadJob = viewModelScope.launch { load() }
            }
            return
        }
        if (state.loading || state.error != null) return
        when (state.kind) {
            ReaderKind.TEXT -> {
                if (seekRequest != null) return
                seekRequest = SeekTarget(state.progress, lastAnchorBlock, lastAnchorOffset, lastScrollFraction)
            }
            ReaderKind.EPUB -> {
                val epubBook = epub ?: return
                if (state.chapterIndex !in epubBook.chapters.indices) return
                if (seekRequest != null) return
                pendingRestoreChapter = state.chapterIndex
                pendingRestoreRatio = lastChapterRatio
                pendingRestoreAnchorBlock = lastAnchorBlock
                pendingRestoreAnchorOffset = lastAnchorOffset
                pendingRestoreScrollFraction = lastScrollFraction
                openChapter(state.chapterIndex, restore = true)
            }
            ReaderKind.PDF -> {
                // ViewModel 复用时把内存里最新的页内偏移重新下发给列表，
                // 否则只会按页首对齐，看起来像是往上偏了一截
                state = state.copy(restoreScrollFraction = lastScrollFraction)
                commands.tryEmit(ReaderCommand.PdfPage(state.pageIndex, lastScrollFraction, animated = false))
            }
        }
    }

    /** 由 UI 在翻页时上报：当前页、总页数。同页重复上报直接忽略，避免无谓重组与写盘。 */
    fun onPagePosition(page: Int, total: Int) {
        val s = state
        if (s.kind == ReaderKind.PDF) return
        // 页码与总页数都没变（例如滚动中同一页被连续采样）则什么都不做
        if (s.pageIndex == page && s.totalPages == total) return
        val ratio = if (total <= 1) 0f else page.toFloat() / (total - 1)
        val progress = when (s.kind) {
            ReaderKind.EPUB -> {
                lastChapterRatio = ratio
                val count = epub?.chapters?.size ?: 1
                ((s.chapterIndex + ratio) / count.coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            else -> ratio
        }
        state = s.copy(progress = progress, totalPages = total, pageIndex = page)
        persistSoon()
    }

    fun onPdfProgress(page: Int) {
        val s = state
        val total = s.pageCount
        if (total <= 0 || s.pageIndex == page) return
        state = s.copy(
            pageIndex = page,
            progress = page.toFloat() / total,
        )
        persistSoon()
    }

    /**
     * UI 滚动时高频上报「页首内容锚点 + 页内已滚出比例」。
     * 刻意只写普通字段、不碰 [state]：每帧调用也不会触发任何重组；
     * 写盘瞬间读取这三个值，即可得到与排版无关的精确位置。
     */
    fun onScrollSample(block: Int, offset: Int, fraction: Float) {
        lastAnchorBlock = block
        lastAnchorOffset = offset
        lastScrollFraction = fraction.coerceIn(0f, 1f)
    }

    fun seekTo(ratio: Float, animated: Boolean = true) {
        val target = ratio.coerceIn(0f, 1f)
        // 主动跳转后旧的页内采样立即失效，等待列表重新上报，避免把上一处的偏移带到新页
        lastAnchorBlock = -1
        lastAnchorOffset = 0
        lastScrollFraction = 0f
        when (state.kind) {
            ReaderKind.PDF -> {
                val page = (target * state.pageCount).roundToInt().coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
                // 精确跳转直接落位：跨几十上百页时不做长距离动画滚动
                commands.tryEmit(ReaderCommand.PdfPage(page, animated = animated))
                state = state.copy(progress = target, pageIndex = page)
            }
            ReaderKind.EPUB -> {
                val count = epub?.chapters?.size ?: return
                if (count == 0) return
                val exact = target * count
                val index = exact.toInt().coerceIn(0, count - 1)
                val within = (exact - index).coerceIn(0f, 1f)
                if (index == state.chapterIndex) {
                    seekRequest = SeekTarget(within)
                } else {
                    pendingRestoreChapter = index
                    pendingRestoreRatio = within
                    pendingRestoreAnchorBlock = -1
                    pendingRestoreAnchorOffset = 0
                    pendingRestoreScrollFraction = 0f
                    openChapter(index, restore = true)
                }
            }
            ReaderKind.TEXT -> seekRequest = SeekTarget(target)
        }
    }

    /**
     * 跳转面板的「指定跳转」：按 1 起的页码 / 章号精确落位。
     * EPUB 直接按章打开，不走全书比例反算 —— seekTo 里 `toInt()` 截断在
     * 浮点边界上会偏一章，且会把章内比例吃掉；PDF / TEXT 由 [JumpMath] 换算，
     * 分母与各自的分页反算公式一致，不会差一页。一律不做长距离动画。
     */
    fun jumpToNumber(number: Int) {
        val s = state
        if (s.kind == ReaderKind.EPUB) {
            val count = epub?.chapters?.size ?: return
            val index = (number - 1).coerceIn(0, count - 1)
            if (index == s.chapterIndex) {
                seekRequest = SeekTarget(0f)
            } else {
                pendingRestoreChapter = index
                pendingRestoreRatio = 0f
                pendingRestoreAnchorBlock = -1
                pendingRestoreAnchorOffset = 0
                pendingRestoreScrollFraction = 0f
                openChapter(index, restore = true)
            }
            return
        }
        seekTo(JumpMath.numberToRatio(number, JumpMath.total(s), s.kind), animated = false)
    }

    fun imageBytes(path: String): ByteArray? {
        // Markdown 支持内嵌 SVG data URI；限制编码长度，避免超大字符串导致额外内存峰值。
        val prefix = "data:image/svg+xml;base64,"
        if (path.startsWith(prefix, ignoreCase = true)) {
            val encoded = path.substring(prefix.length)
            if (encoded.length > 44 * 1024 * 1024) return null
            return runCatching {
                android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                    .takeIf { it.size <= 32 * 1024 * 1024 }
            }.getOrNull()
        }
        return runCatching { epub?.readImage(path) }.getOrNull()
    }

    private fun progressKey(s: ReaderState, chapterRatio: Float) = ProgressKey(
        s.progress, s.chapterIndex, chapterRatio, s.pageIndex, s.totalPages,
        lastAnchorBlock, lastAnchorOffset,
    )

    private fun persistSoon() {
        // 只有完整位置键与上次落盘完全相同才跳过。旧实现用「全书进度 + 章号」
        // 加 0.0002 阈值，章内翻页常被误判为无变化而整段不落盘。
        if (progressKey(state, lastChapterRatio) == lastPersistedKey) return
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(700)
            val snapshot = state
            val book = snapshot.book ?: return@launch
            // 防抖到点的这一刻才取最新采样值，避免把 700ms 内的中间位置写进去
            val key = progressKey(snapshot, lastChapterRatio)
            try {
                repo.updateProgress(
                    book.id, snapshot.progress, snapshot.chapterIndex, lastChapterRatio,
                    lastAnchorBlock, lastAnchorOffset, lastScrollFraction,
                )
                // 只有真正写入成功后才记为已落盘；DataStore 短暂失败时允许后续重试。
                lastPersistedKey = key
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 阅读位置写入失败不应让阅读界面崩溃；下一次位置变化会重新尝试。
            }
        }
    }

    /** 离开阅读界面时立即落盘：取消防抖任务，并用不受 ViewModel 生命周期影响的通道写入。 */
    fun persistNow() {
        persistJob?.cancel()
        persistJob = null
        val snapshot = state
        val book = snapshot.book ?: return
        lastPersistedKey = progressKey(snapshot, lastChapterRatio)
        repo.persistProgressNow(
            book.id, snapshot.progress, snapshot.chapterIndex, lastChapterRatio,
            lastAnchorBlock, lastAnchorOffset, lastScrollFraction,
        )
    }

    // ------------------------------------------------------------------ 书签

    fun currentBookmark(): Bookmark {
        val s = state
        val label = when (s.kind) {
            ReaderKind.PDF -> "第 ${(s.pageIndex + 1).coerceAtMost(s.pageCount.coerceAtLeast(1))} 页"
            ReaderKind.EPUB -> s.chapterTitles.getOrNull(s.chapterIndex)?.take(24) ?: "第 ${s.chapterIndex + 1} 章"
            ReaderKind.TEXT -> if (s.totalPages > 0) "第 ${s.pageIndex + 1} / ${s.totalPages} 页" else "约 ${(s.progress * 100).roundToInt()}% 处"
        }
        return Bookmark(
            label = label,
            chapterIndex = s.chapterIndex,
            progress = s.progress,
            chapterProgress = lastChapterRatio,
            createdAt = System.currentTimeMillis(),
        )
    }

    fun isBookmarked(): Boolean {
        val s = state
        val list = s.book?.bookmarks ?: return false
        return list.any { it.chapterIndex == s.chapterIndex && abs(it.progress - s.progress) < 0.02f }
    }

    fun toggleBookmark(onResult: (Boolean) -> Unit) {
        val book = state.book ?: return
        val mark = currentBookmark()
        viewModelScope.launch {
            val added = repo.toggleBookmark(book, mark)
            val fresh = repo.snapshot().firstOrNull { it.id == book.id }
            state = state.copy(book = fresh ?: book)
            onResult(added)
        }
    }

    fun removeBookmark(mark: Bookmark) {
        val book = state.book ?: return
        viewModelScope.launch {
            val fresh = book.copy(bookmarks = book.bookmarks.filterNot { it.createdAt == mark.createdAt })
            repo.update(fresh)
            state = state.copy(book = fresh)
        }
    }

    fun updateSetting(block: suspend (SettingsRepository) -> Unit) {
        viewModelScope.launch { block(settingsRepo) }
    }

    /**
     * Release a book when the reader screen is left. ViewModels are retained by the Activity,
     * so onCleared() alone is too late when users open several different books in one session.
     * Progress must be persisted by the caller before invoking this method.
     */
    fun releaseSession() {
        loadJob?.cancel()
        chapterJob?.cancel()
        prefetchJob?.cancel()
        persistJob?.cancel()
        loadJob = null
        chapterJob = null
        prefetchJob = null
        persistJob = null

        runCatching { epub?.close() }
        runCatching { pdf?.close() }
        epub = null
        pdf = null

        doc = RichDoc()
        seekRequest = null
        anchorRequest = null
        pendingRestoreChapter = -1
        pendingRestoreRatio = 0f
        pendingRestoreAnchorBlock = -1
        pendingRestoreAnchorOffset = 0
        pendingRestoreScrollFraction = 0f
        lastChapterRatio = 0f
        lastAnchorBlock = -1
        lastAnchorOffset = 0
        lastScrollFraction = 0f
        lastPersistedKey = null
        state = ReaderState(loading = false)
    }

    override fun onCleared() {
        releaseSession()
        super.onCleared()
    }
}
