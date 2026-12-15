package com.lume.reader

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.lume.reader.data.FontStore
import com.lume.reader.data.LibraryRepository
import com.lume.reader.data.SettingsRepository
import com.lume.reader.vm.LibraryViewModel
import com.lume.reader.vm.ReaderViewModel

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val library: LibraryRepository = LibraryRepository(appContext)
    val settings: SettingsRepository = SettingsRepository(appContext)
    val fonts: FontStore = FontStore(appContext)
}

class LumeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class LumeViewModelFactory(private val container: AppContainer, private val bookId: String? = null) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(LibraryViewModel::class.java) ->
                LibraryViewModel(container.library, container.settings, container.fonts) as T

            modelClass.isAssignableFrom(ReaderViewModel::class.java) ->
                ReaderViewModel(container.library, container.settings, container.fonts, bookId ?: error("缺少书籍 ID")) as T

            else -> error("Unknown ViewModel: ${modelClass.name}")
        }
    }
}
