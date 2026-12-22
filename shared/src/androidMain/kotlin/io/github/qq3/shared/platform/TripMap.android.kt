package io.github.qq3.shared.platform

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Android 端天地图轨迹地图：系统 WebView + 内联 HTML。
 *
 * 不依赖任何 WebView 库——Android 系统 WebView 原生可用。
 * 页面加载完成后通过 evaluateJavascript 注入轨迹；
 * key 内联在 HTML（buildTripMapHtmlOf，MapHtml.kt）。
 */
@Composable
internal fun AndroidTripTrackMap(
    tiandituKey: String,
    trackJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    // Key 改变时重置加载态并重建 WebView：factory 只在首次组合执行，
    // 不重建的话旧 Key 会一直留在已加载的 HTML 里。
    var pageReady by remember(tiandituKey) { mutableStateOf(false) }

    Box(modifier) {
        key(tiandituKey) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    MapWebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String?) {
                                pageReady = true
                            }
                        }
                        loadDataWithBaseURL(
                            // 给 WebView 一个天地图域名作为文档来源，避免 about:blank
                            // 导致相对资源和浏览器端 Key 校验异常。
                            /* baseUrl = */ "https://api.tianditu.gov.cn/",
                            /* data = */ buildTripMapHtmlOf(tiandituKey),
                            /* mimeType = */ "text/html",
                            /* encoding = */ "utf-8",
                            /* historyUrl = */ null,
                        )
                    }
                },
                update = { web ->
                    // onPageFinished 后每次重组都重画（renderTrack 内部先清旧覆盖物，幂等）
                    if (pageReady) {
                        web.evaluateJavascript("window.renderTrack($trackJson);", null)
                    }
                },
            )
        }
        if (!pageReady) {
            Box(Modifier.fillMaxSize()) { fallback() }
        }
    }
}
