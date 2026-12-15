package com.lume.reader.vm

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lume.reader.data.Book
import com.lume.reader.data.BookFormat
import com.lume.reader.data.LibraryRepository
import com.lume.reader.data.ReaderSettings
import com.lume.reader.data.SettingsRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repo: LibraryRepository,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {

    val books = repo.books
        .map<List<Book>, List<Book>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ReaderSettings())

    var filter by mutableStateOf(0)
        private set
    var query by mutableStateOf("")
        private set
    var importing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    fun applyFilter(value: Int) {
        filter = value
    }

    fun applyQuery(value: String) {
        query = value
    }

    fun clearMessage() {
        message = null
    }

    fun visibleBooks(all: List<Book>): List<Book> {
        val filtered = when (filter) {
            1 -> all.filter { it.progress > 0.001f }
            2 -> all.filter { it.type == BookFormat.MD }
            3 -> all.filter { it.type == BookFormat.TXT }
            4 -> all.filter { it.type == BookFormat.EPUB }
            5 -> all.filter { it.type == BookFormat.PDF }
            else -> all
        }
        if (query.isBlank()) return filtered
        val q = query.trim()
        return filtered.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.fileName.contains(q, ignoreCase = true) ||
                (it.author?.contains(q, ignoreCase = true) == true)
        }
    }

    fun import(uris: List<Uri>, onFirstImported: (String) -> Unit = {}) {
        if (uris.isEmpty()) return
        if (importing) return
        viewModelScope.launch {
            importing = true
            try {
                val result = repo.import(uris)
                message = buildString {
                    if (result.added > 0) append("已导入 ${result.added} 本")
                    if (result.duplicated > 0) {
                        if (isNotEmpty()) append("，")
                        append("${result.duplicated} 本已在书库")
                    }
                    if (result.failed > 0) {
                        if (isNotEmpty()) append("，")
                        append("已跳过 ${result.failed} 个文件")
                    }
                }.ifEmpty { "没有可导入的文件" }
                result.firstId?.let(onFirstImported)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message?.takeIf { it.isNotBlank() } ?: "导入失败，请检查文件权限后重试"
            } finally {
                importing = false
            }
        }
    }

    fun delete(book: Book) {
        viewModelScope.launch {
            repo.delete(book)
            message = "已移除《${book.title}》"
        }
    }

    fun setLibraryView(view: Int) = viewModelScope.launch { settingsRepo.setLibraryView(view) }

    fun setThemeMode(mode: Int) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }

    fun setSeed(index: Int) = viewModelScope.launch { settingsRepo.setSeed(index) }

    fun setAppIcon(index: Int) = viewModelScope.launch { settingsRepo.setAppIcon(index) }
}
