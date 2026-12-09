package io.github.qq3.shared.platform

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Android 端高德轨迹地图：系统 WebView + 内联 HTML。
 *
 * 不依赖任何 WebView 库——Android 系统 WebView 原生可用。
 * 页面加载完成后通过 evaluateJavascript 注入轨迹；
 * key/安全密钥内联在 HTML（buildTripMapHtmlOf，jvmCommon MapHtml.kt）。
 */
@Composable
internal fun AndroidTripTrackMap(
    amapKey: String,
    securityJsCode: String,
    trackJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    var pageReady by remember { mutableStateOf(false) }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            pageReady = true
                        }
                    }
                    loadDataWithBaseURL(
                        /* baseUrl = */ null,
                        /* data = */ buildTripMapHtmlOf(amapKey, securityJsCode),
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
        if (!pageReady) {
            Box(Modifier.fillMaxSize()) { fallback() }
        }
    }
}
