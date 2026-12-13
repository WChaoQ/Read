package com.lume.reader.data

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lume.reader.format.BookProbe
import com.lume.reader.format.TextRead
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

private val Context.libraryStore by preferencesDataStore(name = "lume_library")

/**
 * 书库仓库。
 * 导入只在书库登记源文件的 SAF uri（并申请持久化读权限），不复制、不落盘；
 * 打开时直接读源文件，移除时只删登记与封面缓存，源文件保持原样。
 */
class LibraryRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val listSerializer = ListSerializer(Book.serializer())
    private val key = stringPreferencesKey("books")

    private val coversDir = java.io.File(context.filesDir, "covers").apply { mkdirs() }

    /** 与 Activity / ViewModel 生命周期解耦的写盘作用域，保证退出瞬间的进度一定落盘。 */
    private val durableScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val books: Flow<List<Book>> = context.libraryStore.data
        // JSON 反序列化与整库排序放到 IO 线程：阅读时每翻一页都会写盘并触发一次重建，
        // 若留在收集者（主线程）会造成掉帧；distinctUntilChanged 再挡掉内容相同的重复发射。
        .map { prefs -> prefs[key]?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() } ?: emptyList() }
        .map { list -> list.sortedByDescending { if (it.lastOpenedAt > 0) it.lastOpenedAt else it.addedAt } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    /**
     * 封面只允许从应用自己的 covers 目录读取。书库元数据来自本地持久化存储，
     * 因此不能把其中的任意路径直接交给 Image：既避免损坏路径，也避免路径穿越。
     */
    fun coverOf(book: Book): java.io.File? {
        val path = book.coverFile ?: return null
        val root = runCatching { coversDir.canonicalFile }.getOrNull() ?: return null
        val file = runCatching { java.io.File(path).canonicalFile }.getOrNull() ?: return null
        return file.takeIf { it.parentFile == root && it.isFile && it.length() > 0L }
    }

    /** 导入结果：成功数量 + 失败/重复的数量。 */
    data class ImportResult(
        val added: Int,
        val duplicated: Int,
        val failed: Int,
        val firstId: String? = null,
    )

    suspend fun import(uris: List<Uri>): ImportResult = withContext(Dispatchers.IO) {
        var added = 0
        var duplicated = 0
        var failed = 0
        val existing = snapshot()
        val created = mutableListOf<Book>()

        for (uri in uris) {
            // 大批量导入期间若界面退出或任务被取消，立即停止后续文件处理。
            val outcome = try {
                Result.success(importOne(uri, existing, created))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            when {
                outcome.isFailure -> failed++
                outcome.getOrNull() == true -> added++
                else -> duplicated++
            }
        }
        if (created.isNotEmpty()) {
            mutate { list -> list.addAll(0, created) }
        }
        ImportResult(added, duplicated, failed, created.firstOrNull()?.id)
    }

    /** true = 新增，false = 已存在该文件 */
    private fun importOne(uri: Uri, existing: List<Book>, created: MutableList<Book>): Boolean {
        // 申请跨重启的持久化读权限（OpenDocument 返回的 uri 支持；ACTION_VIEW 的临时 uri 会失败，忽略）
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        val displayName = queryDisplayName(uri) ?: "未命名文件"
        // 扩展名 -> MIME -> 文件头，尽量识别内容而不是筛掉文件
        val format = BookProbe.detect(
            name = displayName,
            mime = runCatching { context.contentResolver.getType(uri) }.getOrNull(),
        ) { readHead(uri, 16 * 1024) }
            ?: error("无法识别「$displayName」的格式（支持 md / txt / epub / pdf）")

        val size = querySize(uri) ?: run {
            openPfd(uri)?.use { it.statSize } ?: 0L
        }

        // 只按 SAF Uri 判重。文件名与大小并不能唯一标识文件：
        // 两本不同的书完全可能同名同字节数，不能因此误报为重复。
        val sourceUri = uri.toString()
        if (existing.any { it.contentUri == sourceUri } || created.any { it.contentUri == sourceUri }) {
            return false
        }

        val id = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        val info = BookProbe.probe(
            format,
            BookProbe.guessTitle(displayName),
            stream = { context.contentResolver.openInputStream(uri) },
            pfd = { openPfd(uri) },
        )
        val coverFile = info.cover?.let { bytes ->
            java.io.File(coversDir, "$id.img").also { runCatching { it.writeBytes(bytes) } }
        }

        created += Book(
            id = id,
            fileName = displayName,
            title = info.title?.takeIf { it.isNotBlank() } ?: BookProbe.guessTitle(displayName),
            author = info.author,
            format = format.name,
            sizeBytes = size,
            addedAt = System.currentTimeMillis(),
            totalChapters = info.chapters,
            coverFile = coverFile?.absolutePath,
            accentIndex = displayName.hashCode().mod(6),
            progress = 0f,
            contentUri = sourceUri,
        )
        return true
    }

    /** 只读文件头若干字节，用于格式嗅探，避免为判断格式把大文件整个读入。 */
    private fun readHead(uri: Uri, max: Int): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(max)
            var read = 0
            while (read < max) {
                val n = input.read(buffer, read, max - read)
                if (n <= 0) break
                read += n
            }
            if (read == max) buffer else buffer.copyOf(read)
        }
    }.getOrNull()

    private fun queryDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun querySize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index)
            }
        }
        null
    }.getOrNull()

    // -------------------------------------------------------------- 源文件访问

    fun uriOf(book: Book): Uri = Uri.parse(book.contentUri)

    /** 打开源文件描述符（EPUB / PDF 用）。 */
    fun openPfd(book: Book): ParcelFileDescriptor? = openPfd(uriOf(book))

    private fun openPfd(uri: Uri): ParcelFileDescriptor? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")
    }.getOrNull()

    /** 读取源文件字节（MD / TXT 用）。 */
    fun readBytes(book: Book): ByteArray? = readBytes(uriOf(book))

    private fun readBytes(uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()

    /**
     * 直接把源文件解码成文本。
     * 与「readBytes().decode()」相比不再同时驻留「整份字节数组 + 完整字符串」两份数据，
     * 十兆级文本可省下一份与文件等大的内存，避免打开大书时触发 GC 抖动。
     * 先按头部嗅探的编码严格解码；若中途遇到非法序列（头部全是 ASCII、正文却是 GBK），
     * 重新打开流按 GB18030 再解一次。
     */
    fun readText(book: Book): String? {
        val uri = uriOf(book)
        val head = readHead(uri, 8 * 1024) ?: return null
        val (charset, skip) = TextRead.charsetOf(head)
        decodeStream(uri, charset, skip)?.let { return it }
        return decodeStream(uri, Charset.forName("GB18030"), 0)
    }

    private fun decodeStream(uri: Uri, charset: Charset, skip: Int): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { ins ->
            var remaining = skip
            while (remaining > 0) {
                if (ins.read() < 0) break
                remaining--
            }
            val decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            InputStreamReader(ins, decoder).use { it.readText() }
        }
    }.getOrNull()

    // -------------------------------------------------------------- 书库操作

    suspend fun snapshot(): List<Book> = withContext(Dispatchers.IO) {
        context.libraryStore.data.first()[key]
            ?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun update(book: Book) = withContext(Dispatchers.IO) {
        mutate { list ->
            val index = list.indexOfFirst { it.id == book.id }
            if (index >= 0) list[index] = book else list.add(0, book)
        }
    }

    suspend fun updateProgress(
        bookId: String,
        progress: Float,
        chapterIndex: Int,
        chapterProgress: Float,
        anchorBlock: Int = -1,
        anchorOffset: Int = 0,
        scrollFraction: Float = 0f,
    ) = withContext(Dispatchers.IO) {
        writeProgress(bookId, progress, chapterIndex, chapterProgress, anchorBlock, anchorOffset, scrollFraction)
    }

    /**
     * 退出阅读界面时的最终落盘。刻意使用 Repository（Application 级单例）自己的 scope，
     * 而不是 viewModelScope：按返回键后 Activity 可能立刻销毁并取消 ViewModel 协程，
     * 那样最后一次位置会写不进去，下次打开便回到更早的位置。
     */
    fun persistProgressNow(
        bookId: String,
        progress: Float,
        chapterIndex: Int,
        chapterProgress: Float,
        anchorBlock: Int,
        anchorOffset: Int,
        scrollFraction: Float,
    ) {
        durableScope.launch {
            runCatching {
                writeProgress(bookId, progress, chapterIndex, chapterProgress, anchorBlock, anchorOffset, scrollFraction)
            }
        }
    }

    private suspend fun writeProgress(
        bookId: String,
        progress: Float,
        chapterIndex: Int,
        chapterProgress: Float,
        anchorBlock: Int,
        anchorOffset: Int,
        scrollFraction: Float,
    ) {
        mutate { list ->
            val index = list.indexOfFirst { it.id == bookId }
            if (index >= 0) {
                list[index] = list[index].copy(
                    progress = progress,
                    chapterIndex = chapterIndex,
                    chapterProgress = chapterProgress,
                    anchorBlock = anchorBlock,
                    anchorOffset = anchorOffset,
                    scrollFraction = scrollFraction.coerceIn(0f, 1f),
                    lastOpenedAt = System.currentTimeMillis(),
                )
            }
        }
    }

    suspend fun markOpened(bookId: String) = withContext(Dispatchers.IO) {
        mutate { list ->
            val index = list.indexOfFirst { it.id == bookId }
            if (index >= 0) list[index] = list[index].copy(lastOpenedAt = System.currentTimeMillis())
        }
    }

    suspend fun toggleBookmark(book: Book, bookmark: Bookmark): Boolean = withContext(Dispatchers.IO) {
        var added = false
        mutate { list ->
            val index = list.indexOfFirst { it.id == book.id }
            if (index >= 0) {
                val current = list[index]
                val existing = current.bookmarks.indexOfFirst {
                    it.chapterIndex == bookmark.chapterIndex && kotlin.math.abs(it.progress - bookmark.progress) < 0.01f
                }
                val updated = if (existing >= 0) {
                    current.bookmarks.toMutableList().also { it.removeAt(existing) }
                } else {
                    added = true
                    (current.bookmarks + bookmark).sortedBy { it.chapterIndex * 1000 + it.progress * 1000 }
                }
                list[index] = current.copy(bookmarks = updated)
            }
        }
        added
    }

    /** 只把书移出书库并清理封面缓存，源文件保持原样。 */
    suspend fun delete(book: Book) = withContext(Dispatchers.IO) {
        runCatching { coverOf(book)?.delete() }
        mutate { list -> list.removeAll { it.id == book.id } }
    }

    private suspend fun mutate(block: (MutableList<Book>) -> Unit) {
        context.libraryStore.edit { prefs ->
            val list = prefs[key]
                ?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }
                ?.toMutableList()
                ?: mutableListOf()
            block(list)
            prefs[key] = json.encodeToString(listSerializer, list)
        }
    }
}
