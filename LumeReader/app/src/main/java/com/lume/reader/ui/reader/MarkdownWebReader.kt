package com.lume.reader.ui.reader

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lume.reader.format.MarkdownHtmlRenderer

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MarkdownWebReader(
    source: String,
    style: ReaderStyle,
    onPosition: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnPosition by rememberUpdatedState(onPosition)
    val html = MarkdownHtmlRenderer.render(
        source = source,
        foreground = style.colors.fg,
        background = style.colors.bg,
        accent = style.colors.accent,
        muted = style.colors.muted,
    )
    AndroidView(
        modifier = modifier,
        factory = { context ->
            object : WebView(context) {
                override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
                    super.onScrollChanged(l, t, oldl, oldt)
                    val range = (contentHeight * scale - height).toFloat().coerceAtLeast(1f)
                    val ratio = (scrollY / range).coerceIn(0f, 1f)
                    latestOnPosition((ratio * 100f).toInt(), 101)
                }
            }.apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.loadsImagesAutomatically = true
                settings.blockNetworkLoads = false
                isVerticalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = true
                }
            }
        },
        update = { view ->
            if (view.tag != html) {
                val oldY = view.scrollY
                view.tag = html
                view.loadDataWithBaseURL(
                    "https://lume-reader.invalid/",
                    html,
                    "text/html",
                    "UTF-8",
                    null,
                )
                view.post { view.scrollTo(0, oldY) }
            }
        },
        onRelease = { it.stopLoading(); it.destroy() },
    )
}
