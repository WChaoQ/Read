package com.wchaoq.reader.vm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wchaoq.reader.data.Book
import com.wchaoq.reader.data.BookFormat
import com.wchaoq.reader.data.LibraryRepository
import com.wchaoq.reader.data.ReaderSettings
import com.wchaoq.reader.data.SettingsRepository
import com.wchaoq.reader.data.TocItem
import com.wchaoq.reader.format.EpubBook
import com.wchaoq.reader.format.RichDoc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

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
    val toc: List<TocItem> = emptyList(),
    /** 章节标题表：目录改成树形后条目数不再等于章节数，标题栏与书签不能再查 toc。 */
    val chapterTitles: List<String> = emptyList(),
    /** 章节 / 页数总量，供翻章边界与底部「第 N / M 章」显示。 */
    val chapterCount: Int = 0,
    val chapterIndex: Int = 0,
    val totalPages: Int = 0,
    val pageIndex: Int = 0,
    val progress: Float = 0f,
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
    /** Explicit user navigation overrides a pending chapter-boundary bridge. */
    val force: Boolean = false,
    /** If set, only the requested target layout may consume this transition seek. */
    val targetVertical: Boolean? = null,
)

class ReaderViewModel(

    private val repo: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    private val bookId: String,
) : ViewModel() {

    var state by mutableStateOf(ReaderState())
        private set

    var settings by mutableStateOf(ReaderSettings())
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

    private var epub: EpubBook? = null
    private var chapterPrefetchJob: Job? = null
    private var prefetchedChapter = -1
    /** 全书内容与章节边界作为一个不可拆分的文档快照发布，所有引擎共用全书 block 坐标。 */
    private var readerDocument: ReaderDocument = ReaderDocument.Empty
    private val combinedBlocks get() = readerDocument.blocks
    private val chapterStarts get() = readerDocument.chapterStarts
    private val chapterEnds get() = readerDocument.chapterEnds
    val chapterStartBlockIndices: Set<Int> get() = readerDocument.chapterStartIndices

    /** Current chapter range in the shared full-book block coordinate system (end exclusive). */
    val activeChapterStartBlock: Int get() = readerDocument.chapterStart(state.chapterIndex)
    val activeChapterEndBlock: Int get() = readerDocument.chapterEnd(state.chapterIndex)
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
    @Volatile private var lastPosition = ReaderPosition()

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
        loadJob = viewModelScope.launch { load() }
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
            if (book.type != BookFormat.EPUB) error("当前版本仅支持 EPUB 文件")

            // EPUB 容器/OPF 读取与 DataStore 首次设置读取并行，避免启动时空等设置。
            val bookFile = coroutineScope {
                val opening = async(Dispatchers.IO) {
                    val pfd = repo.openPfd(book)
                        ?: error("无法读取源文件，可能已被移动或删除，请重新导入")
                    EpubBook.open(pfd)
                }
                // Settings normally arrive while the EPUB container is opening. Do not
                // let a slow DataStore read hold the first page hostage: after a short
                // grace period the reader can appear with defaults and reflow once the
                // persisted settings arrive.
                withTimeoutOrNull(200) { settingsReady.await() }
                opening.await()
            }
            loadEpub(book, bookFile)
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

    private suspend fun loadEpub(book: Book, bookFile: EpubBook) {
        epub = bookFile

        // First build a lightweight global index. Chapter bodies are parsed one at a time;
        // EpubBook's bounded LRU retains only the active chapter and its neighbors.
        val chapterCounts = ArrayList<Int>(bookFile.chapters.size)
        // Sequentially parsing every chapter makes large books appear stuck even though
        // the work is off the main thread. Parse a small bounded batch concurrently:
        // this overlaps ZIP reads and HTML tokenization without creating an unbounded
        // number of chapter-sized strings/Block lists on low-memory devices.
        bookFile.chapters.indices.toList().chunked(2).forEach { batch ->
            val counts = coroutineScope {
                batch.map { chapterIndex ->
                    async(Dispatchers.IO) { bookFile.chapterBlocks(chapterIndex).size }
                }.awaitAll()
            }
            chapterCounts.addAll(counts)
        }
        val starts = ArrayList<Int>(chapterCounts.size)
        val ends = ArrayList<Int>(chapterCounts.size)
        var totalBlocks = 0
        chapterCounts.forEach { count ->
            starts += totalBlocks
            totalBlocks += count
            ends += totalBlocks
        }
        val windowedBlocks = ChapterBlockList(chapterCounts) { chapterIndex ->
            bookFile.chapterBlocks(chapterIndex)
        }
        readerDocument = ReaderDocument(
            blocks = windowedBlocks,
            chapterStarts = starts,
            chapterEnds = ends,
        )

        val restoreIndex = book.chapterIndex.coerceIn(0, (bookFile.chapters.size - 1).coerceAtLeast(0))
        // Warm the restore target before publishing the reader as ready. Adjacent chapters
        // are then prefetched asynchronously, without retaining the whole book.
        withContext(Dispatchers.IO) { bookFile.chapterBlocks(restoreIndex) }

        val fallback = bookFile.chapters.mapIndexed { index, chapter ->
            TocItem(title = chapter.title, level = 0, anchor = "ch$index", chapterIndex = index)
        }
        val toc = bookFile.tocItems.ifEmpty { fallback }
        val index = book.chapterIndex.coerceIn(0, (bookFile.chapters.size - 1).coerceAtLeast(0))
        state = state.copy(
            toc = toc,
            chapterTitles = bookFile.chapters.map { it.title },
            chapterCount = bookFile.chapters.size,
            chapterIndex = index,
            loading = false,
            book = book,
            progress = book.progress,
        )
        doc = RichDoc(blocks = combinedBlocks, title = bookFile.title)
        lastPosition = ReaderPosition(
            blockIndex = book.anchorBlock,
            characterOffset = book.anchorOffset,
            blockFraction = book.scrollFraction,
        ).normalized()
        pendingRestoreChapter = index
        pendingRestoreRatio = book.chapterProgress
        pendingRestoreAnchorBlock = book.anchorBlock
        pendingRestoreAnchorOffset = book.anchorOffset
        pendingRestoreScrollFraction = book.scrollFraction
        openChapter(index, restore = true)
    }

    // ------------------------------------------------------------------ 章节

    /**
     * 定位到某一章，但不替换正文列表。所有章节一直处于同一个 LazyColumn 中，
     * 因此普通手势滚动跨越章节边界时没有切章、重建或位置归零过程。
     */
    fun openChapter(index: Int, restore: Boolean = false, scanDirection: Int = 1, anchorId: String? = null, forceSeek: Boolean = false) {
        val book = epub ?: return
        if (index !in book.chapters.indices || combinedBlocks.isEmpty()) return

        var target = index
        // spine 中的空章节没有内容块，按方向跳过；非空章节不触发列表替换。
        while (target in book.chapters.indices && chapterStarts[target] == chapterEnds[target]) {
            target += if (scanDirection >= 0) 1 else -1
        }
        if (target !in book.chapters.indices || chapterStarts[target] == chapterEnds[target]) return

        val start = chapterStarts[target]
        val end = chapterEnds[target]
        val localCount = end - start
        prefetchChapterWindow(target)
        val locatedLocal = anchorId?.let { id ->
            combinedBlocks.subList(start, end).indexOfFirst { it.anchor == id }
        } ?: -1
        val restoring = restore && pendingRestoreChapter == index
        // DataStore continues storing a chapter-local block index for backward compatibility.
        val savedLocal = if (restoring) pendingRestoreAnchorBlock else -1
        val savedIsInTarget = savedLocal in 0 until localCount
        val ratio = when {
            locatedLocal >= 0 -> 0f
            restoring -> pendingRestoreRatio
            else -> 0f
        }
        val globalAnchor = when {
            locatedLocal >= 0 -> start + locatedLocal
            savedIsInTarget -> start + savedLocal
            else -> start + ((localCount - 1).coerceAtLeast(0) * ratio.coerceIn(0f, 1f)).toInt()
        }
        val offset = if (locatedLocal >= 0) 0 else if (savedIsInTarget) pendingRestoreAnchorOffset else 0
        val fraction = if (locatedLocal >= 0) 0f else if (savedIsInTarget) pendingRestoreScrollFraction else 0f

        pendingRestoreChapter = -1
        pendingRestoreAnchorBlock = -1
        pendingRestoreAnchorOffset = 0
        pendingRestoreScrollFraction = 0f
        lastChapterRatio = ratio
        // Runtime anchors always use the full-book block coordinate system.
        // Only the persisted Book field remains chapter-local for backward compatibility.
        lastPosition = ReaderPosition(globalAnchor, offset, fraction).normalized()

        state = state.copy(
            chapterIndex = target,
            pageIndex = (globalAnchor - start).coerceAtLeast(0),
            totalPages = localCount,
            progress = ((target + ratio) / book.chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f),
        )
        // 同一份 combinedBlocks 保持不变；只发送定位请求，LazyColumn 本身不重建。
        seekRequest = SeekTarget(ratio, globalAnchor, offset, fraction, force = forceSeek)
        persistSoon()
    }

    /** 兼容旧调用点；真正的连续阅读不再依赖边界自动切章。 */
    fun openAdjacentChapter(delta: Int) {
        val target = state.chapterIndex + delta
        if (target !in chapterStarts.indices) return
        pendingRestoreChapter = target
        pendingRestoreRatio = if (delta < 0) 1f else 0f
        pendingRestoreAnchorBlock = -1
        pendingRestoreAnchorOffset = 0
        pendingRestoreScrollFraction = 0f
        openChapter(target, restore = true, scanDirection = delta)
    }

    fun goToToc(item: TocItem) {
        if (item.navigable) openChapter(item.chapterIndex, anchorId = item.fragment.takeIf { it.isNotBlank() }, forceSeek = true)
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
        if (state.book == null) {
            if (!state.loading && loadJob?.isActive != true) {
                state = ReaderState(loading = true)
                loadJob = viewModelScope.launch { load() }
            }
            return
        }
        if (state.loading || state.error != null) return
        val epubBook = epub ?: return
        if (state.chapterIndex !in epubBook.chapters.indices || seekRequest != null) return
        pendingRestoreChapter = state.chapterIndex
        pendingRestoreRatio = lastChapterRatio
        pendingRestoreAnchorBlock = persistedAnchorBlock()
        pendingRestoreAnchorOffset = lastPosition.characterOffset
        pendingRestoreScrollFraction = lastPosition.blockFraction
        openChapter(state.chapterIndex, restore = true)
    }

    /** UI 上报当前 EPUB 章节内页码和总页数。 */
    /** page 在连续模式中是全书拼接列表里的全局 block 索引。 */
    fun onPagePosition(page: Int, total: Int) {
        if (page !in combinedBlocks.indices || chapterStarts.isEmpty()) return
        val chapter = readerDocument.chapterIndexForBlock(page)
        if (chapter < 0) return
        val start = chapterStarts[chapter]
        val end = chapterEnds[chapter]
        val localCount = (end - start).coerceAtLeast(1)
        val localIndex = (page - start).coerceIn(0, localCount - 1)
        val ratio = if (localCount <= 1) 0f else localIndex.toFloat() / (localCount - 1)
        val s = state
        val progress = ((chapter + ratio) / chapterStarts.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        if (s.chapterIndex == chapter && s.pageIndex == localIndex && s.totalPages == localCount) return
        lastChapterRatio = ratio
        state = s.copy(
            chapterIndex = chapter,
            progress = progress,
            totalPages = localCount,
            pageIndex = localIndex,
        )
        persistSoon()
    }

    /**
     * UI 滚动时高频上报「页首内容锚点 + 页内已滚出比例」。
     * 刻意只写普通字段、不碰 [state]：每帧调用也不会触发任何重组；
     * 写盘瞬间读取这三个值，即可得到与排版无关的精确位置。
     */
    fun onScrollSample(block: Int, offset: Int, fraction: Float) {
        // UI samples and all in-memory navigation use one coordinate system: full-book indices.
        // Conversion to the legacy chapter-local persisted field happens only at the storage edge.
        lastPosition = ReaderPosition(block, offset, fraction).normalized()
        val chapter = readerDocument.chapterIndexForBlock(block)
        if (chapter >= 0) {
            // Start loading the next chapter before the LazyColumn reaches its first
            // item. Triggering prefetch only after the chapter boundary is crossed is
            // too late: ChapterBlockList.get() is synchronous and a cache miss there
            // would decompress/parse XHTML on the UI thread during item composition.
            val chapterStart = chapterStarts[chapter]
            val chapterEnd = chapterEnds[chapter]
            val prefetchTarget = if (
                chapter + 1 < chapterStarts.size &&
                block >= (chapterEnd - PREFETCH_AHEAD_BLOCKS).coerceAtLeast(chapterStart)
            ) chapter + 1 else chapter
            if (prefetchTarget != prefetchedChapter) prefetchChapterWindow(prefetchTarget)
        }
    }

    fun seekTo(ratio: Float, animated: Boolean = true) {
        val target = ratio.coerceIn(0f, 1f)
        val count = chapterStarts.size
        if (count == 0) return
        val exact = target * count
        val index = exact.toInt().coerceIn(0, count - 1)
        val within = (exact - index).coerceIn(0f, 1f)
        pendingRestoreChapter = index
        pendingRestoreRatio = within
        pendingRestoreAnchorBlock = -1
        pendingRestoreAnchorOffset = 0
        pendingRestoreScrollFraction = 0f
        openChapter(index, restore = true)
    }

    fun imageBytes(path: String): ByteArray? {
        return runCatching { epub?.readImage(path) }.getOrNull()
    }

    /**
     * Keep a three-chapter working set around the reading position. Parsing runs on IO;
     * EpubBook's access-ordered LRU evicts chapters as the window moves.
     */
    private companion object {
        const val PREFETCH_AHEAD_BLOCKS = 8
    }

    private fun prefetchChapterWindow(center: Int) {
        val book = epub ?: return
        if (center !in book.chapters.indices || center == prefetchedChapter) return
        prefetchedChapter = center
        chapterPrefetchJob?.cancel()
        chapterPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            val candidates = listOf(center, center - 1, center + 1)
                .filter { it in book.chapters.indices }
            for (chapter in candidates) {
                if (!kotlin.coroutines.coroutineContext.isActive) break
                book.chapterBlocks(chapter)
            }
        }
    }

    /** Convert the runtime full-book anchor to the legacy chapter-local storage format. */
    private fun persistedAnchorBlock(): Int {
        val global = lastPosition.blockIndex
        if (global !in combinedBlocks.indices || chapterStarts.isEmpty()) return -1
        val chapter = readerDocument.chapterIndexForBlock(global)
        if (chapter < 0) return -1
        return global - chapterStarts[chapter]
    }

    private fun progressKey(s: ReaderState, chapterRatio: Float) = ProgressKey(
        s.progress, s.chapterIndex, chapterRatio, s.pageIndex, s.totalPages,
        lastPosition.blockIndex, lastPosition.characterOffset,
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
                    persistedAnchorBlock(), lastPosition.characterOffset, lastPosition.blockFraction,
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
            persistedAnchorBlock(), lastPosition.characterOffset, lastPosition.blockFraction,
        )
    }


    /**
     * 模式切换前把实时滚动锚点转成一次定位请求。
     * 这样 LazyColumn 被 Pager 替换时不会把新模式的初始页误设为封面。
     */
    fun prepareModeSwitch(targetVertical: Boolean? = null) {
        if (chapterStarts.isEmpty()) return

        // The visible flow anchor is authoritative. ReaderState may lag behind the
        // LazyColumn sample by one frame while the viewport crosses a chapter boundary.
        val sampled = lastPosition.normalized()
        val resolved = resolveChapterReadingPosition(chapterStarts, chapterEnds, sampled.blockIndex)
        val chapter = resolved?.chapterIndex ?: state.chapterIndex
        val start = chapterStarts.getOrNull(chapter) ?: return
        val end = chapterEnds.getOrNull(chapter) ?: return
        val fallbackLocal = ((end - start - 1).coerceAtLeast(0) * lastChapterRatio)
            .toInt().coerceIn(0, (end - start - 1).coerceAtLeast(0))
        val global = sampled.blockIndex.takeIf { it in start until end } ?: (start + fallbackLocal)
        val local = (global - start).coerceIn(0, (end - start - 1).coerceAtLeast(0))
        val ratio = resolved?.takeIf { it.chapterIndex == chapter }?.chapterRatio
            ?: if (end - start <= 1) 0f else local.toFloat() / (end - start - 1)

        lastChapterRatio = ratio
        state = state.copy(
            chapterIndex = chapter,
            pageIndex = local,
            totalPages = (end - start).coerceAtLeast(1),
            progress = ((chapter + ratio) / chapterStarts.size.coerceAtLeast(1)).coerceIn(0f, 1f),
        )
        seekRequest = SeekTarget(
            ratio = ratio,
            anchorBlock = global,
            anchorOffset = sampled.characterOffset,
            scrollFraction = sampled.blockFraction,
            targetVertical = targetVertical,
        )
        persistSoon()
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
        persistJob?.cancel()
        chapterPrefetchJob?.cancel()
        chapterPrefetchJob = null
        prefetchedChapter = -1
        loadJob = null
        persistJob = null

        runCatching { epub?.close() }
        epub = null

        doc = RichDoc()
        readerDocument = ReaderDocument.Empty
        seekRequest = null
        anchorRequest = null
        pendingRestoreChapter = -1
        pendingRestoreRatio = 0f
        pendingRestoreAnchorBlock = -1
        pendingRestoreAnchorOffset = 0
        pendingRestoreScrollFraction = 0f
        lastChapterRatio = 0f
        lastPosition = ReaderPosition()
        lastPersistedKey = null
        state = ReaderState(loading = false)
    }

    override fun onCleared() {
        releaseSession()
        super.onCleared()
    }
}
