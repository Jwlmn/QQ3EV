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
 * Android 端首页爱车位置小地图：系统 WebView + 内联 HTML（单点模式）。
 *
 * 页面不随坐标重建；坐标变化通过 evaluateJavascript 调 renderPoint 移动 Marker。
 */
@Composable
internal fun AndroidVehicleLocationMap(
    tiandituKey: String,
    pointJson: String,
    myPointJson: String?,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    // Key 改变时重置加载态并重建 WebView，避免旧 Key 留在已加载的 HTML 里。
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
                            "https://api.tianditu.gov.cn/",
                            buildTripMapHtmlOf(tiandituKey),
                            "text/html",
                            "utf-8",
                            null,
                        )
                    }
                },
                update = { web ->
                    if (pageReady) {
                        if (myPointJson != null) {
                            web.evaluateJavascript("window.renderMyLocation($myPointJson);", null)
                        } else {
                            web.evaluateJavascript("window.renderMyLocation(null);", null)
                        }
                        web.evaluateJavascript("window.renderPoint($pointJson);", null)
                    }
                },
            )
        }
        if (!pageReady) {
            Box(Modifier.fillMaxSize()) { fallback() }
        }
    }
}
