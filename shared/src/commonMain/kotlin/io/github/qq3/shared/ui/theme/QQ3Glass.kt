package io.github.qq3.shared.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.glass.GlassStyle

/**
 * 液态玻璃（Liquid Glass）材质。
 *
 * 设计取舍：本项目是**浅色白底**界面，玻璃的价值不在「炫技」而在**层次**——
 * 让底部导航与浮动提示从内容上「浮」起来，滚动时透过玻璃看到被折射的内容。
 * 因此参数刻意压得很保守：白色高透明底 + 极轻镜面高光 + 软边，
 * 避免出现 iOS 26 那种强折射导致文字发花、可读性下降的问题。
 *
 * 使用前提：被玻璃覆盖的内容必须挂了 `Modifier.hazeSource(hazeState)`，
 * 否则玻璃采样不到任何背景，会退化成一块几乎看不见的透明方块。
 *
 * 性能：玻璃每帧都要重绘采样区。导航栏与 Toast 是常驻/浮层，默认使用；
 * 内容卡片（[cardStyle]）每张都要一次离屏合成，首页一屏约 8 张，
 * 因此默认不启用，由用户在「我的 → 毛玻璃特效」里主动开启。
 */
// Haze 2.x 的玻璃材质仍标记为实验性 API。
// 集中在这一处 OptIn，避免每个用到玻璃的组件都各写一遍注解。
@OptIn(ExperimentalHazeApi::class)
object QQ3Glass {

    /**
     * 导航栏材质：白底高不透明（0.72）。
     *
     * 导航栏是常驻元素，上方会持续有内容滚过。透光太多会让图标与文字
     * 和背后的内容「打架」，因此这里取较高的白色 alpha 作为兜底，
     * 保证 [QQ3Colors.Ink] 文字在任何内容上都维持 4.5:1 以上对比。
     */
    @Composable
    fun navBarStyle(): GlassStyle = remember {
        GlassStyle {
            tint(Color.White.copy(alpha = 0.72f))
            specularIntensity(0.30f)
            ambientResponse(0.55f)
            edgeSoftness(8.dp)
            surfaceProfile(dev.chrisbanes.haze.glass.SurfaceProfile.Squircle)
        }
    }

    /**
     * 浮动提示材质：比导航栏更透（0.55）。
     *
     * Toast 是瞬时元素，位置在顶部、背后通常是大面积同色内容，
     * 可以放低不透明度换取更明显的玻璃感；文字仍用近黑保证对比。
     */
    @Composable
    fun toastStyle(): GlassStyle = remember {
        GlassStyle {
            tint(Color.White.copy(alpha = 0.55f))
            specularIntensity(0.45f)
            ambientResponse(0.6f)
            edgeSoftness(12.dp)
            surfaceProfile(dev.chrisbanes.haze.glass.SurfaceProfile.Squircle)
        }
    }

    /**
     * 卡片材质：云母（Mica）风格——半透白底（0.58）+ 放大透出的背景色 + 压低镜面高光。
     *
     * 云母的特征是「底色漫开」而不是「边缘折射」：环境底的冷蓝与暖光透过卡片
     * 柔和地铺开，表面基本是平的。因此这里把镜面高光压到 0.12、色度放大到 1.6，
     * 让颜色透出来；再把白底降到 0.58，否则颜色被白色盖住，看起来与纯白卡片无异。
     *
     * 只在「我的 → 毛玻璃特效」开启时才会用到（见 [LocalCardHazeState]）；
     * 0.58 是文字可读性的下限，再低卡片内的灰色说明文字会发虚。
     */
    @Composable
    fun cardStyle(shape: RoundedCornerShape = RoundedCornerShape(QQ3Shapes.Card)): GlassStyle =
        remember(shape) {
            GlassStyle {
                tint(Color.White.copy(alpha = 0.58f))
                chromaMultiplier(1.6f)
                specularIntensity(0.12f)
                ambientResponse(0.35f)
                edgeSoftness(10.dp)
                this.shape(shape)
                surfaceProfile(dev.chrisbanes.haze.glass.SurfaceProfile.Squircle)
            }
        }
}
