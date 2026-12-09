package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 行程轨迹地图桥。
 *
 * 双端各自内嵌 WebView 渲染高德 JS API 2.0（Web 端 key，见 secrets.properties）：
 * - Android：系统 WebView，加载内联 HTML。
 * - Desktop：KCEF（首次运行自动下载 Chromium 组件），加载内联 HTML。
 *
 * [amapKey] / [securityJsCode] 来自本地 secrets.properties，由各端入口注入，
 * 不进 git、不硬编码。轨迹坐标通过 evaluateJavaScript 注入页面。
 * 加载失败 / 未初始化时 [fallback] 兜底展示。
 */
@Composable
expect fun TripTrackMap(
    amapKey: String,
    securityJsCode: String,
    trackJson: String,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
)

/**
 * 爱车当前位置小地图（首页）。
 *
 * 复用同一高德 HTML 模板；单点模式：蓝 Marker + zoom 16 居中。
 * [pointJson] 为 `{"lon":..,"lat":..}` JSON 对象字符串，null 时整卡隐藏由调用方处理。
 * 坐标经 WGS84→GCJ02 纠偏（HTML 内置），若实测服务端已是 GCJ02 可关纠偏。
 */
@Composable
expect fun VehicleLocationMap(
    amapKey: String,
    securityJsCode: String,
    pointJson: String,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
)
