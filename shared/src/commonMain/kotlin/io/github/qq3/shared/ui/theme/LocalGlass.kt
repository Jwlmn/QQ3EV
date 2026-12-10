package io.github.qq3.shared.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import dev.chrisbanes.haze.HazeState

/**
 * 内容卡片的玻璃采样源。
 *
 * 为什么用 CompositionLocal 而不是逐层传参：卡片散落在 7 个页面里，
 * 一层层把 HazeState 传下去会污染所有页面签名，而这些页面本身并不关心玻璃。
 * 由 App 层在根部 provide，卡片按需读取；读不到（null）时退回普通白卡，
 * 这样预览、测试与未来其它平台入口都不会因为缺玻璃而崩。
 *
 * ⚠️ 这里传入的必须是**环境底**的 HazeState，不能是内容区自己的。
 * 卡片本身在被内容区捕获的图层内，若采样同一个 state 会形成自引用递归。
 */
val LocalCardHazeState = compositionLocalOf<HazeState?> { null }

/**
 * 便捷读取：返回 null 表示当前不在玻璃环境内，调用方应退回纯白卡片。
 */
@Composable
fun rememberCardHazeState(): HazeState? = LocalCardHazeState.current
