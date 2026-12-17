package com.wchaoq.reader.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 自定义字体仓库：用户导入的 ttf / otf / ttc 字体复制到应用私有 fonts 目录。
 * （字体文件需要常驻访问，这里落盘的是字体文件本身，与书籍源文件无关。）
 */
class FontStore(private val context: Context) {

    val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }

    companion object {
        private val SUPPORTED = setOf("ttf", "otf", "ttc")
        private const val MAX_FONT_BYTES = 64L * 1024L * 1024L
        fun isSupported(name: String) = name.substringAfterLast('.', "").lowercase() in SUPPORTED
    }

    /** 已导入字体文件名列表（按导入时间倒序）。 */
    fun list(): List<String> =
        fontsDir.listFiles { f -> isSupported(f.name) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { it.name }
            ?: emptyList()

    /** 文件名来自 DataStore，始终压缩为单个路径段，禁止越出私有 fonts 目录。 */
    fun fileOf(name: String): File = File(fontsDir, File(name).name)

    /** 导入字体，返回文件名；不支持或读取失败返回 null。 */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = queryName(uri) ?: return@withContext null
        if (!isSupported(name)) return@withContext null
        val reportedSize = querySize(uri)
        require(reportedSize == null || reportedSize < 0 || reportedSize <= MAX_FONT_BYTES) {
            "字体文件超过 64 MiB 限制或文件大小无效"
        }
        val target = uniqueFile(name)
        val temp = File.createTempFile("font-import-", ".tmp", fontsDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("无法读取所选字体文件")
            input.buffered(256 * 1024).use { source ->
                temp.outputStream().buffered(256 * 1024).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total in 1..MAX_FONT_BYTES) { "字体文件超过 64 MiB 限制或内容为空" }
                        output.write(buffer, 0, count)
                    }
                }
            }
            Typeface.createFromFile(temp)
            check(temp.renameTo(target)) { "字体文件保存失败，请检查存储空间" }
            synchronized(typefaceCache) { typefaceCache.clear() }
            target.name
        } catch (error: Exception) {
            temp.delete()
            target.delete()
            throw error
        } finally {
            temp.delete()
        }
    }

    fun delete(name: String) {
        runCatching { fileOf(name).delete() }
        synchronized(typefaceCache) { typefaceCache.remove(name) }
    }

    /** 已加载字体的缓存：切字号 / 行距会频繁重建排版样式，避免每次都重新解析字体文件。 */
    private val typefaceCache = object : LinkedHashMap<String, Typeface?>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Typeface?>?): Boolean = size > 8
    }

    /** 加载字体，失败返回 null（由调用方回退到内置字体）。 */
    fun typeface(name: String?): Typeface? {
        if (name.isNullOrBlank()) return null
        synchronized(typefaceCache) { if (typefaceCache.containsKey(name)) return typefaceCache[name] }
        val f = fileOf(name)
        val loaded = if (!f.exists()) null else runCatching { Typeface.createFromFile(f) }.getOrNull()
        synchronized(typefaceCache) { typefaceCache[name] = loaded }
        return loaded
    }

    private fun uniqueFile(name: String): File {
        var target = File(fontsDir, name)
        if (!target.exists()) return target
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.')
        var i = 1
        while (target.exists()) {
            target = File(fontsDir, "$base-$i.$ext")
            i++
        }
        return target
    }

    private fun querySize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
            } else null
        }
    }.getOrNull()

    private fun queryName(uri: Uri): String? {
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
}
