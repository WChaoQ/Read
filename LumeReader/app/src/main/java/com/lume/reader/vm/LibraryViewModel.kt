package com.lume.reader.vm

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lume.reader.data.Book
import com.lume.reader.data.FontStore
import com.lume.reader.data.LibraryRepository
import com.lume.reader.data.ReaderSettings
import com.lume.reader.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    var importedFonts by mutableStateOf(fonts.list())\n        private set\n\n    fun importFont(uri: Uri, onResult: (String?) -> Unit) {\n        viewModelScope.launch {\n            val name = fonts.import(uri)\n            importedFonts = fonts.list()\n            if (name != null) {\n                withContext(Dispatchers.IO) { fonts.typeface(name) }\n                settingsRepo.setCustomFont(name)\n            }\n            onResult(name)\n        }\n    }\n\n    fun selectFont(name: String?) {\n        viewModelScope.launch {\n            if (name != null) withContext(Dispatchers.IO) { fonts.typeface(name) }\n            settingsRepo.setCustomFont(name)\n        }\n    }\n\n    fun deleteFont(name: String) {\n        viewModelScope.launch {\n            if (settingsRepo.settings.let { flow -> flow } != null) { /* settings state is applied by DataStore */ }\n            fonts.delete(name)\n            importedFonts = fonts.list()\n        }\n    }\n\n    var importing by mutableStateOf(false)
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
            repo.delete(book)
            message = "已移除《${book.title}》"
        }
    }


    fun setThemeMode(mode: Int) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }

    fun setThemeColor(color: String) = viewModelScope.launch { settingsRepo.setThemeColor(color) }

    fun setAppIcon(index: Int) = viewModelScope.launch { settingsRepo.setAppIcon(index) }
}
