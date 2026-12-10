package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Glass
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.rememberCardHazeState

/**
 * 发丝描边：白卡在浅灰画布上的层次来源。
 *
 * 上一版靠 2dp 投影区分卡片与背景。浅色界面上投影会显脏、边缘发灰，
 * 而且每张卡都要走一次阴影合成。改成 1dp 描边后：
 * - 边缘干净锐利，符合「简单大气」的目标
 * - 渲染开销更低，长列表滚动更稳
 *
 * ⚠️ 必须在 `clip()` **之后**调用，否则描边会被裁掉一半。
 */
fun Modifier.hairlineBorder(
    shape: RoundedCornerShape,
    color: androidx.compose.ui.graphics.Color = QQ3Colors.Hairline,
): Modifier = this.border(androidx.compose.foundation.BorderStroke(1.dp, color), shape)

/**
 * 卡片底材质修饰符：有玻璃环境就用玻璃，否则退回纯白。
 *
 * 抽成 Modifier 扩展而不是包一层容器，是为了不改动各组件现有的
 * `clip → background → padding` 结构——那些组件还带着自己的对齐、
 * 间距与内部布局，重写成容器会牵动大量无关代码。
 *
 * 用法：把 `.clip(shape).background(QQ3Colors.Surface)` 换成
 * `.glassCardSurface(shape)` 即可，顺序与语义完全等价。
 */
@OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
@Composable
fun Modifier.glassCardSurface(
    shape: RoundedCornerShape = RoundedCornerShape(QQ3Shapes.Card),
): Modifier {
    val hazeState = rememberCardHazeState()
    return if (hazeState != null) {
        val style = QQ3Glass.cardStyle(shape)
        this
            .clip(shape)
            .hazeGlass(input = HazeInput.Sources(hazeState), style = style)
    } else {
        this
            .clip(shape)
            .background(QQ3Colors.Surface)
    }
}

/**
 * 标准内容卡片：白底 + 发丝描边 + 统一内边距，**带液态玻璃材质**。
 *
 * 全项目的内容分组都走这一个入口，避免每处各写一遍
 * `clip → background → border → padding` 而漏掉其中一步。
 *
 * 玻璃的实现方式：
 * - 从 [rememberCardHazeState] 取环境采样源（App 层注入）
 * - 取不到就退回纯白 + 描边（预览、测试、未来其它平台入口）
 *
 * 卡片的不透明度取 0.86：既保留材质感，又保证卡内文字与数字的对比度
 * 不受背后内容影响——车况数字的准确性比玻璃观感重要得多。
 */
@OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(QQ3Shapes.Card),
    contentPadding: Dp = QQ3Spacing.md,
    glass: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .let { if (glass) it.glassCardSurface(shape) else it.clip(shape).background(QQ3Colors.Surface) }
            .hairlineBorder(shape)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * 卡内嵌套面：输入框底、进度槽、图标底片。
 *
 * 比卡片再深一档，用来在不加描边的前提下区分「卡片里的子块」。
 */
@Composable
fun MutedBox(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(QQ3Shapes.Small),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(QQ3Colors.SurfaceMuted),
        content = content,
    )
}
