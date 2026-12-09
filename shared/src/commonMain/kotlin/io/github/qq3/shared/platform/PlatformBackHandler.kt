package io.github.qq3.shared.platform

import androidx.compose.runtime.Composable

/**
 * 平台返回处理桥。
 *
 * Android：接管系统返回事件（含 12+ 的两侧内滑手势）——二级页时拦截并
 * 回到 Tab 根页，避免一划直接退到桌面；非二级页不拦截，系统返回照常
 * 退出应用（Android 标准行为）。
 *
 * 桌面（macOS）：没有系统返回手势/事件，空实现即"不存在"，无害。
 *
 * [enabled] 为 false 时本处理器完全不生效（Android 上系统返回穿透）。
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
