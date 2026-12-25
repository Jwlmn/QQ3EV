package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import io.github.qq3.shared.ui.theme.QQ3Colors

/**
 * 页面环境底：极淡的冷色晕染。
 *
 * 为什么需要它：液态玻璃本质是「折射身后的东西」。白底黑字界面若卡片下面
 * 只有一块纯色画布，玻璃折射出来的还是同一个颜色，视觉上等于什么都没做。
 * 因此在画布上铺一层几乎看不出的冷色渐变，玻璃卡片的边缘高光与折射才有内容可采样。
 *
 * 强度刻意压到 0.03~0.05 alpha：目标是"隐约有层次"，
 * 不是"渐变海报"。若后续觉得多余，删掉这个 Composable 并让卡片改用纯白即可。
 *
 * [hazeState] 由这里独占：它只捕获这层背景，不捕获页面内容。
 * 这样内容卡片采样它不会形成自引用（卡片本身不在这个 source 里）。
 */
@Composable
fun PageBackdrop(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .hazeSource(hazeState)
            .background(QQ3Colors.Canvas)
            .drawBehind {
                // 左上偏蓝、右上偏暖、右下偏中性，三团柔光斜向铺开。
                // 顶部两团对应参考图的「车图/座舱照片」氛围，但保持极低 alpha，
                // 只给玻璃卡片提供可折射的层次，不抢正文。
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            QQ3Colors.Accent.copy(alpha = 0.07f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.06f),
                        radius = size.minDimension * 0.85f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            QQ3Colors.HeroWarm.copy(alpha = 0.55f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.95f, size.height * 0.02f),
                        radius = size.minDimension * 0.7f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            QQ3Colors.Ink.copy(alpha = 0.03f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.78f),
                        radius = size.minDimension * 0.75f,
                    ),
                )
            },
    )
}
