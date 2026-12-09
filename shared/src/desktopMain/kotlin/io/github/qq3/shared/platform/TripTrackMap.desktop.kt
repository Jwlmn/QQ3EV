package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Desktop 实现：KCEF WebView 加载内联 HTML + 高德 JS API 2.0。
 *
 * KCEF 由桌面应用入口（desktop Main.kt）提前初始化；
 * 未初始化完成或失败时走 [fallback]。
 * 具体实现见 [DesktopTripTrackMap]（TripTrackMapDesktop.kt）。
 */
@Composable
actual fun TripTrackMap(
    amapKey: String,
    securityJsCode: String,
    trackJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    DesktopTripTrackMap(amapKey, securityJsCode, trackJson, modifier, fallback)
}

@Composable
actual fun VehicleLocationMap(
    amapKey: String,
    securityJsCode: String,
    pointJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    DesktopVehicleLocationMap(amapKey, securityJsCode, pointJson, modifier, fallback)
}
