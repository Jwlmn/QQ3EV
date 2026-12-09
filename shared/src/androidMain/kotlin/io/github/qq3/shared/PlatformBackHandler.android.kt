package io.github.qq3.shared.platform

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/**
 * Android 实现：直接桥接 androidx.activity.compose.BackHandler。
 *
 * 系统返回事件（含边缘内滑手势）在 enabled=true 时被拦截并交给 [onBack]；
 * enabled=false 时 BackHandler 自身不注册，返回事件穿透给系统。
 */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
