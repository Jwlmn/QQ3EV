package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Glass
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.rememberCardHazeState
import io.github.qq3.shared.ui.theme.QQ3Type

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
 * [SectionCard] 标题的视觉强度。
 *
 * - [Strong]：默认，12sp SemiBold 黑字——卡内还有其它行标签时，标题要压得住
 * - [Muted]：11sp 常规次级灰——卡的内容自明（如地图），标题只是注脚
 */
enum class TitleTone { Strong, Muted }

/**
 * 带标题的内容卡片：标题画在卡内顶部，卡片边界即分组边界。
 *
 * 为什么把二级标题收进卡里（替代卡外的 [SectionTitle]）：
 * 1. **归属明确**——卡外标题与卡片是两种独立物件，读者要靠位置猜标题管到哪；
 *    一页有两张相邻卡片时（如「本地缓存」下的统计卡 + 清除卡）尤其含糊。
 *    标题进卡后，卡片边界直接说明了归属。
 * 2. **少一层悬浮元素**——页面上只剩「卡片」一种物件，视线不必在标题与卡之间来回。
 * 3. **省高度**——每个区块省掉卡外约 24dp（标题行 + 底部留白）。
 *
 * 标题样式与 [SectionTitle] 刻意不同：卡外标题是 11sp 灰色 overline，只做安静注脚；
 * 卡内标题用 12sp + SemiBold + [QQ3Colors.Ink]，因为卡内还有「名称 / 车型」这类
 * 灰色 regular 的行标签，若标题也灰，两者就分不出谁是标题。
 *
 * 不加分隔线：延续项目「靠留白分组」的做法，标题与内容间隔 [titleGap] 即可。
 *
 * [bleedContent] 用于地图这类**需要贴住卡片边缘**的内容：开启后标题仍带内边距，
 * 内容区左右与底部不留白，图片可以铺满到圆角处。关闭时（默认）内容与标题同样留白。
 *
 * 不适用场景：一个标题下有多张卡时（如行程页按日期分组的列表）——那种情况
 * 标题无法归属到单张卡，应继续用卡外的 [SectionTitle]。
 */
@OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(QQ3Shapes.Card),
    contentPadding: Dp = QQ3Spacing.md,
    /** 标题与内容的间隔。默认 12dp：比卡内行距（8dp）大，比卡片内边距（16dp）小。 */
    titleGap: Dp = 12.dp,
    /** 内容贴边：左右与底部不留白，适合地图/图片；标题仍有内边距。 */
    bleedContent: Boolean = false,
    glass: Boolean = true,
    /**
     * 标题行右侧的附加控件（如开关）。
     *
     * 存在的理由：有些卡片的主体就是一个开关（预约充电），把开关放在标题
     * 同一行比「标题一行 + 开关一行」省掉整整 30dp 高度，且「开关管的就是
     * 这张卡」这件事由位置直接说明，不需要再写一行副标题解释。
     */
    trailing: (@Composable () -> Unit)? = null,
    /**
     * 标题视觉强度。默认 [TitleTone.Strong]：12sp SemiBold 黑字。
     *
     * [TitleTone.Muted] 降到 11sp 常规次级灰，并前置一枚 [leadingIcon]。
     * 用于「内容本身就是全部信息、标题只是注脚」的卡，如首页地图：
     * 真机实测 12sp 黑字「当前位置」在一张以图片为主的卡上过于扎眼，
     * 把视线从地图拉到了标题上。
     */
    titleTone: TitleTone = TitleTone.Strong,
    /** 弱化标题左侧的小图标；只在 [TitleTone.Muted] 下生效。 */
    leadingIcon: IconKind? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .let { if (glass) it.glassCardSurface(shape) else it.clip(shape).background(QQ3Colors.Surface) }
            .hairlineBorder(shape)
            // 标题单独加内边距，而不是给整卡加：贴边内容需要逃出这个内边距。
            .padding(
                top = contentPadding,
                start = contentPadding,
                end = contentPadding,
            ),
    ) {
        if (trailing == null) {
            if (titleTone == TitleTone.Muted) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    leadingIcon?.let {
                        QQ3Icon(it, QQ3Colors.InkSecondary, size = 14.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = title,
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    text = title,
                    fontSize = QQ3Type.Label,
                    fontWeight = FontWeight.SemiBold,
                    color = QQ3Colors.Ink,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            // 有附加控件时标题让位给控件：标题占剩余宽度，控件贴右。
            // 用 Row 而不是 Box，避免开关与长标题在极端字号下重叠。
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontSize = QQ3Type.Label,
                    fontWeight = FontWeight.SemiBold,
                    color = QQ3Colors.Ink,
                    modifier = Modifier.weight(1f),
                )
                trailing()
            }
        }
        Spacer(Modifier.height(titleGap))
        if (bleedContent) {
            // 贴边内容：底部不留白，让图片铺到卡片圆角
            content()
        } else {
            Column(Modifier.padding(bottom = contentPadding)) { content() }
        }
    }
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
