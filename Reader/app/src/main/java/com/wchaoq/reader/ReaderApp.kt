package com.wchaoq.reader

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.wchaoq.reader.data.FontStore
import com.wchaoq.reader.data.LibraryRepository
import com.wchaoq.reader.data.SettingsRepository
import com.wchaoq.reader.vm.LibraryViewModel
import com.wchaoq.reader.vm.ReaderViewModel

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val library: LibraryRepository = LibraryRepository(appContext)
    val settings: SettingsRepository = SettingsRepository(appContext)
    val fonts: FontStore = FontStore(appContext)
}

class ReaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class ReaderViewModelFactory(private val container: AppContainer, private val bookId: String? = null) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(LibraryViewModel::class.java) ->
                LibraryViewModel(container.library, container.settings, container.fonts) as T

            modelClass.isAssignableFrom(ReaderViewModel::class.java) ->
                ReaderViewModel(container.library, container.settings, bookId ?: error("缺少书籍 ID")) as T

            else -> error("Unknown ViewModel: ${modelClass.name}")
        }
    }
}
