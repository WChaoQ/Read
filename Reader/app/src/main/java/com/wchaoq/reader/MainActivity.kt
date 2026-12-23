package com.wchaoq.reader

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Intent
import android.os.Build
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wchaoq.reader.ui.LibraryScreen
import com.wchaoq.reader.ui.ReaderScreen
import com.wchaoq.reader.ui.SettingsScreen
import com.wchaoq.reader.vm.LibraryViewModel
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import com.wchaoq.reader.ui.theme.ReaderShapes
import com.wchaoq.reader.ui.theme.ReaderTypography
import com.wchaoq.reader.ui.theme.SeedColors
import com.wchaoq.reader.ui.theme.schemeFor
import com.wchaoq.reader.vm.ReaderViewModel

class MainActivity : ComponentActivity() {

    private var incoming by mutableStateOf<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incoming = extract(intent)

        setContent {
            val container = (application as ReaderApp).container
            val libraryVm: LibraryViewModel = viewModel(factory = ReaderViewModelFactory(container))
            val settings by libraryVm.settings.collectAsStateWithLifecycle()
            LaunchedEffect(settings.appIcon) { setLauncherIcon(settings.appIcon) }

            val dark = when (settings.themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val useDynamicColor = settings.themePreset == SeedColors.size && dynamicColorAvailable
            val seedIndex = settings.themePreset.coerceIn(0, SeedColors.lastIndex)
            val seed = SeedColors[seedIndex].second
            val colorScheme = if (useDynamicColor) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else {
                remember(dark, seedIndex) { schemeFor(seed, dark) }
            }
            SideEffect {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(
                colorScheme = colorScheme,
                typography = ReaderTypography,
                shapes = ReaderShapes,
            ) {
                ReaderRoot(
                    container = container,
                    libraryVm = libraryVm,
                    incoming = incoming,
                    settings = settings,
                    onIncomingConsumed = { incoming = emptyList() },
                    onAppIcon = { index -> libraryVm.setAppIcon(index); setLauncherIcon(index) },
                )
            }
        }
    }

    private fun setLauncherIcon(index: Int) {
        val aliases = listOf(
            ".launcher.GreenAlias",
            ".launcher.ParchmentAlias",
            ".launcher.TeaAlias",
            ".launcher.NightAlias",
            ".launcher.BlackAlias",
            ".launcher.MonoLightAlias",
            ".launcher.MonoDarkAlias",
            ".launcher.LinearAlias",
        )
        val selected = index.coerceIn(0, aliases.lastIndex)
        val flags = android.content.pm.PackageManager.DONT_KILL_APP
        // Enable the new launcher entry first so the launcher never temporarily loses the app.
        packageManager.setComponentEnabledSetting(
            ComponentName(this, packageName + aliases[selected]),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            flags,
        )
        aliases.forEachIndexed { i, alias ->
            if (i != selected) {
                packageManager.setComponentEnabledSetting(
                    ComponentName(this, packageName + alias),
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    flags,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val uris = extract(intent)
        if (uris.isNotEmpty()) incoming = uris
    }

    private fun extract(intent: Intent?): List<Uri> {
        intent ?: return emptyList()
        val shared = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            )
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java,
            ).orEmpty()
            else -> emptyList()
        }
        // 只从支持的文件打开/分享动作读取 ClipData，避免把无关 Intent 的附件当作导入请求。
        val clipped = if (intent.action in setOf(
                Intent.ACTION_VIEW,
                Intent.ACTION_SEND,
                Intent.ACTION_SEND_MULTIPLE,
            )
        ) {
            buildList {
                val clip = intent.clipData ?: return@buildList
                for (index in 0 until clip.itemCount) {
                    clip.getItemAt(index).uri?.let(::add)
                }
            }
        } else {
            emptyList()
        }
        // 文件导入只接受 ContentProvider URI；拒绝 file:// 等不受控路径输入。
        return (shared + clipped)
            .filter { it.scheme == ContentResolver.SCHEME_CONTENT }
            .distinct()
    }
}

@Composable
private fun ReaderRoot(
    container: AppContainer,
    libraryVm: LibraryViewModel,
    incoming: List<Uri>,
    settings: com.wchaoq.reader.data.ReaderSettings,
    onIncomingConsumed: () -> Unit,
    onAppIcon: (Int) -> Unit,
) {
    var openBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val booksState by libraryVm.books.collectAsStateWithLifecycle()
    val books = booksState.orEmpty()

    LaunchedEffect(incoming) {
        if (incoming.isNotEmpty()) {
            libraryVm.import(incoming) { id -> openBookId = id }
            onIncomingConsumed()
        }
    }

    val currentId = openBookId
    val route = currentId ?: if (showSettings) "__settings__" else "__library__"

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            (slideInHorizontally(initialOffsetX = { it / 28 }, animationSpec = tween(180)) +
                fadeIn(animationSpec = tween(180))) togetherWith
                (slideOutHorizontally(targetOffsetX = { -it / 36 }, animationSpec = tween(140)) +
                    fadeOut(animationSpec = tween(140)))
        },
        label = "root-screen-transition",
    ) { targetRoute ->
        when (targetRoute) {
            "__settings__" -> SettingsScreen(
                settings = settings,
                importedFonts = libraryVm.importedFonts,
                onBack = { showSettings = false },
                onThemeMode = libraryVm::setThemeMode,
                onThemePreset = libraryVm::setThemePreset,
                onAppIcon = onAppIcon,
                onImportFont = libraryVm::importFont,
                onDeleteFont = libraryVm::deleteFont,
            )

            "__library__" -> LibraryScreen(
                books = books,
                libraryLoaded = booksState != null,
                importing = libraryVm.importing,
                message = libraryVm.message,
                onClearMessage = libraryVm::clearMessage,
                onImportUris = { libraryVm.import(it) },
                onOpen = { openBookId = it.id },
                onDelete = libraryVm::delete,
                onSettings = { showSettings = true },
            )

            else -> {
                val readerVm: ReaderViewModel = viewModel(
                    key = "reader-$targetRoute",
                    factory = ReaderViewModelFactory(container, targetRoute),
                )
                BackHandler(enabled = currentId == targetRoute) {
                    readerVm.persistNow()
                    openBookId = null
                }
                ReaderScreen(
                    vm = readerVm,
                    importedFonts = libraryVm.importedFonts,
                    onCustomFont = libraryVm::selectFont,
                    onBack = {
                        readerVm.persistNow()
                        openBookId = null
                    },
                )
            }
        }
    }
}
