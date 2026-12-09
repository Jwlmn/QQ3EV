package io.github.qq3.shared.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewStateWithHTMLData

/** Desktop KCEF 初始化状态（Main.kt 启动时置 ready）。 */
object KcefState {
    var isReady by mutableStateOf(false)
}

/**
 * Desktop 端高德轨迹地图：KCEF WebView + 内联 HTML。
 *
 * KCEF 由桌面应用入口（Main.kt）初始化；未就绪时走 [fallback] 兜底。
 * 轨迹注入用 webViewNavigator.evaluateJavaScript，页面不随轨迹重建。
 */
@Composable
internal fun DesktopTripTrackMap(
    amapKey: String,
    securityJsCode: String,
    trackJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    if (!KcefState.isReady) {
        Box(modifier) { fallback() }
        return
    }

    // key/安全密钥一次会话固定；页面只随它们重建，轨迹走 JS 注入
    val html = remember(amapKey, securityJsCode) {
        buildTripMapHtmlOf(amapKey, securityJsCode)
    }
    val state = rememberWebViewStateWithHTMLData(data = html)
    val navigator = rememberWebViewNavigator()

    // 页面加载完成后注入轨迹；trackJson 变化也重新画线
    LaunchedEffect(state.isLoading, trackJson) {
        if (!state.isLoading && trackJson.isNotBlank()) {
            navigator.evaluateJavaScript("window.renderTrack($trackJson);")
        }
    }

    Box(modifier) {
        WebView(
            state = state,
            modifier = Modifier.fillMaxSize(),
            captureBackPresses = false,
        )
    }
    DisposableEffect(Unit) {
        onDispose { /* KCEF 生命周期由 Main.kt 管理 */ }
    }
}

/**
 * Desktop 端首页爱车位置小地图：KCEF WebView + 内联 HTML（单点模式）。
 *
 * 坐标变化通过 evaluateJavaScript 调 renderPoint 移动 Marker，页面不重建。
 */
@Composable
internal fun DesktopVehicleLocationMap(
    amapKey: String,
    securityJsCode: String,
    pointJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    if (!KcefState.isReady) {
        Box(modifier) { fallback() }
        return
    }

    val html = remember(amapKey, securityJsCode) {
        buildTripMapHtmlOf(amapKey, securityJsCode)
    }
    val state = rememberWebViewStateWithHTMLData(data = html)
    val navigator = rememberWebViewNavigator()

    LaunchedEffect(state.isLoading, pointJson) {
        if (!state.isLoading && pointJson.isNotBlank()) {
            navigator.evaluateJavaScript("window.renderPoint($pointJson);")
        }
    }

    Box(modifier) {
        WebView(
            state = state,
            modifier = Modifier.fillMaxSize(),
            captureBackPresses = false,
        )
    }
    DisposableEffect(Unit) {
        onDispose { /* KCEF 生命周期由 Main.kt 管理 */ }
    }
}
