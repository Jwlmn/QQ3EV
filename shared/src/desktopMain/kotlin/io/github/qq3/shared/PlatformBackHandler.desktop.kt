package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable

/**
 * 桌面（macOS）实现：无系统返回手势/事件，空实现。
 *
 * 不注册任何东西——桌面的返回由顶栏按钮（showBack=true）承担。
 */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // no-op：桌面没有系统返回事件需要拦截
}
