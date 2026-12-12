package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable
import io.github.qq3.shared.TrackPoint

/**
 * 手机当前坐标（**WGS84**），用于首页「车距我多远」。
 *
 * 只在 [active] 为 true（爱车页可见）且 App 在前台时取位置与申请权限，
 * 切到别的页或退到后台即停，不做后台定位。
 *
 * 返回 null 表示暂时拿不到：未授权、系统定位总开关关着、还没出首个定位结果。
 * 调用方按「未知」处理（显示「—」或不显示），不要用旧坐标猜测。
 *
 * ⚠️ 返回值是 WGS84：系统 `LocationManager` 给的就是它。与车况坐标
 * （GCJ02）算距离前必须先转换，见 [io.github.qq3.shared.GeoCoord.phoneToCarMeters]。
 */
@Composable
expect fun rememberPhoneLocation(active: Boolean): TrackPoint?
