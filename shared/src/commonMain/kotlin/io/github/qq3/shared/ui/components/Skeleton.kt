package io.github.qq3.shared.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 骨架屏：加载态占位。
 *
 * 用呼吸动画代替转圈——转圈会让用户以为卡住，
 * 骨架屏能提前告知内容结构，观感更轻。
 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    corner: Dp = 8.dp,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alpha",
    )
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(QQ3Colors.SurfaceMuted.copy(alpha = alpha)),
    )
}

/** 主页骨架：与真实布局同构，避免加载完成时的跳动。 */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.md))

        // 顶栏：车名 + 状态胶囊 + 刷新按钮
        SkeletonBox(Modifier.fillMaxWidth(0.4f), height = 22.dp)
        SkeletonBox(Modifier.fillMaxWidth(0.25f), height = 12.dp)

        // Hero 车图
        SkeletonBox(Modifier.fillMaxWidth(), height = 196.dp, corner = QQ3Shapes.Hero)

        // 续航三列
        SkeletonBox(Modifier.fillMaxWidth(), height = 96.dp, corner = QQ3Shapes.Card)

        // 充电摘要
        SkeletonBox(Modifier.fillMaxWidth(), height = 168.dp, corner = QQ3Shapes.Card)

        // 四宫格快捷操作
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            repeat(4) {
                SkeletonBox(
                    Modifier.weight(1f),
                    height = 96.dp,
                    corner = QQ3Shapes.Tile,
                )
            }
        }

        // 座舱环境 ∥ 车辆健康
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
            repeat(2) {
                SkeletonBox(
                    Modifier.weight(1f),
                    height = 120.dp,
                    corner = QQ3Shapes.Card,
                )
            }
        }
    }
}
