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
            .background(QQ3Colors.CreamSoft.copy(alpha = alpha)),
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

        // 顶栏
        SkeletonBox(Modifier.fillMaxWidth(0.4f), height = 22.dp)
        SkeletonBox(Modifier.fillMaxWidth(0.25f), height = 12.dp)

        // Hero 车图（同比例）
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(Color.White)
                .padding(QQ3Spacing.md),
        ) {
            Column {
                SkeletonBox(Modifier.fillMaxWidth(), height = 140.dp, corner = 16.dp)
                Spacer(Modifier.height(QQ3Spacing.md))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    repeat(4) {
                        SkeletonBox(Modifier.fillMaxWidth(0.18f), height = 30.dp)
                    }
                }
            }
        }

        // 控制区
        SkeletonBox(Modifier.fillMaxWidth(0.2f), height = 13.dp)
        repeat(2) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            ) {
                repeat(3) {
                    SkeletonBox(
                        Modifier.fillMaxWidth(0.3f),
                        height = 72.dp,
                        corner = QQ3Shapes.Button,
                    )
                }
            }
        }

        // 场景区
        SkeletonBox(Modifier.fillMaxWidth(0.2f), height = 13.dp)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            repeat(4) {
                SkeletonBox(Modifier.fillMaxWidth(0.22f), height = 62.dp, corner = QQ3Shapes.Chip)
            }
        }
    }
}
