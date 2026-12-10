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
 * 性能：玻璃每帧都要重绘采样区，只用于**浮层**（导航栏 / Toast / 弹窗）。
 * 不要给长列表里的每一项都加，否则滚动会明显掉帧。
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
     * 卡片材质：几乎不透（0.86）。
     *
     * 内容卡片的主要职责是「承载信息」，不是表现玻璃。这里只保留
     * 边缘的一点点折射与高光来体现材质感，主体仍是接近纯白的底，
     * 确保卡片内所有文字与数字的对比度不受背景影响。
     */
    @Composable
    fun cardStyle(shape: RoundedCornerShape = RoundedCornerShape(QQ3Shapes.Card)): GlassStyle =
        remember(shape) {
            GlassStyle {
                tint(Color.White.copy(alpha = 0.86f))
                specularIntensity(0.22f)
                ambientResponse(0.45f)
                edgeSoftness(10.dp)
                this.shape(shape)
                surfaceProfile(dev.chrisbanes.haze.glass.SurfaceProfile.Squircle)
            }
        }
}
