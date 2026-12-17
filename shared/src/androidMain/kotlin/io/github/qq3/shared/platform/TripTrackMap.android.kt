package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Android 实现：系统 WebView 加载内联 HTML + 天地图 JS API 4.0。
 *
 * HTML 随 key 变化重建（loadDataWithBaseURL，无本地文件依赖）；
 * 轨迹点约 251 个，通过 evaluateJavascript 注入。
 * 具体实现见 [AndroidTripTrackMap]（TripTrackMap.android.kt）。
 */
@Composable
actual fun TripTrackMap(
    tiandituKey: String,
    trackJson: String,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    AndroidTripTrackMap(tiandituKey, trackJson, modifier, fallback)
}

@Composable
actual fun VehicleLocationMap(
    tiandituKey: String,
    pointJson: String,
    myPointJson: String?,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    AndroidVehicleLocationMap(tiandituKey, pointJson, myPointJson, modifier, fallback)
}
