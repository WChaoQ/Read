package com.wchaoq.reader.vm

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wchaoq.reader.data.Book
import com.wchaoq.reader.data.FontStore
import com.wchaoq.reader.data.LibraryRepository
import com.wchaoq.reader.data.ReaderSettings
import com.wchaoq.reader.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repo: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    private val fonts: FontStore,
) : ViewModel() {

    val books = repo.books
        .map<List<Book>, List<Book>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ReaderSettings())

    var importedFonts by mutableStateOf<List<String>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            val loadedFonts = withContext(Dispatchers.IO) {
                settingsRepo.settings.first().customFont?.let { fonts.typeface(it) }
                fonts.list()
            }
            importedFonts = loadedFonts
        }
    }

    private var fontOperationActive = false

    fun importFont(uri: Uri, onResult: (String?) -> Unit) {
        if (fontOperationActive) return
        viewModelScope.launch {
            fontOperationActive = true
            try {
                val name = fonts.import(uri)
                importedFonts = withContext(Dispatchers.IO) { fonts.list() }
                if (name != null) message = "字体已导入，可在阅读设置中选择"
                onResult(name)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message?.takeIf { it.isNotBlank() } ?: "字体导入失败"
                onResult(null)
            } finally {
                fontOperationActive = false
            }
        }
    }

    fun selectFont(name: String?) {
        if (fontOperationActive) return
        viewModelScope.launch {
            fontOperationActive = true
            try {
                if (name != null) {
                    val loaded = withContext(Dispatchers.IO) { fonts.typeface(name) }
                    if (loaded == null) {
                        message = "字体文件无法读取，已保留当前字体"
                        return@launch
                    }
                }
                settingsRepo.setCustomFont(name)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message?.takeIf { it.isNotBlank() } ?: "字体设置失败"
            } finally {
                fontOperationActive = false
            }
        }
    }

    fun deleteFont(name: String) {
        if (fontOperationActive) return
        viewModelScope.launch {
            fontOperationActive = true
            try {
                if (settings.value.customFont == name) settingsRepo.setCustomFont(null)
                withContext(Dispatchers.IO) { fonts.delete(name) }
                importedFonts = withContext(Dispatchers.IO) { fonts.list() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message?.takeIf { it.isNotBlank() } ?: "字体删除失败"
            } finally {
                fontOperationActive = false
            }
        }
    }

    var importing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    fun clearMessage() {
        message = null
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
            try {
                repo.delete(book)
                message = "已移除《${book.title}》"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message?.takeIf { it.isNotBlank() } ?: "移除书籍失败"
            }
        }
    }


    fun setThemeMode(mode: Int) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }

    fun setThemePreset(index: Int) = viewModelScope.launch { settingsRepo.setThemePreset(index) }

    fun setAppIcon(index: Int) = viewModelScope.launch { settingsRepo.setAppIcon(index) }
}
