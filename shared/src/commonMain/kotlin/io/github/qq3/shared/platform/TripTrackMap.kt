package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 行程轨迹地图桥。
 *
 * 双端各自内嵌 WebView 渲染天地图 JS API 4.0（Web Key，见 secrets.properties）：
 * - Android：系统 WebView，加载内联 HTML。
 * - 具体实现见各平台 actual。
 *
 * [tiandituKey] 来自本地 secrets.properties，由各端入口注入，
 * 不进 git、不硬编码。轨迹坐标通过 evaluateJavaScript 注入页面。
 * 传入的 [trackJson] 坐标已由调用方从 GCJ02 转为 WGS84（天地图使用）。
 * 加载失败 / 未初始化时 [fallback] 兜底展示。
 */
@Composable
expect fun TripTrackMap(
    tiandituKey: String,
    trackJson: String,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
)

/**
 * 爱车当前位置小地图（首页）。
 *
 * 复用同一天地图 HTML 模板；单点模式：Marker + zoom 16 居中。
 * [pointJson] 为 `{"lon":..,"lat":..}` JSON 对象字符串，null 时整卡隐藏由调用方处理。
 * 传入的 [pointJson] 坐标已由调用方从 GCJ02 转为 WGS84（天地图使用）。
 * [myPointJson] 为手机当前位置（已是 WGS84），非空时在地图上显示手机图标；
 * 为 null 时移除该标记。
 */
@Composable
expect fun VehicleLocationMap(
    tiandituKey: String,
    pointJson: String,
    myPointJson: String? = null,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
)
