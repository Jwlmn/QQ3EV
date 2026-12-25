package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 状态胶囊：圆点/图标 + 一行状态文字。
 *
 * 参考图里大量使用「已上锁」「未在充电」这类胶囊。它比纯文字多一层
 * 背景色，在车图或玻璃卡片上都能保持可读；颜色只是辅助，文字本身
 * 始终写清楚状态。
 */
@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: IconKind? = null,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            QQ3Icon(icon, color, size = 13.dp)
        } else {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text,
            fontSize = QQ3Type.Meta,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

/** 通用进度条：进度为 null 时只画底槽，不伪造 0%。 */
@Composable
fun QQ3ProgressBar(
    progress: Float?,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(QQ3Colors.SurfaceMuted),
    ) {
        if (progress != null) {
            val fraction = progress.coerceIn(0f, 1f)
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

/**
 * 快捷磁贴：参考图首页四宫格的单个格子。
 *
 * 图标放在圆形浅色底片上，下面是动作名与一行状态。整格可点，
 * 不可用时整体降低对比度。
 */
@Composable
fun QuickActionTile(
    icon: IconKind,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stateText: String? = null,
    enabled: Boolean = true,
    accent: Color = QQ3Colors.Accent,
    glass: Boolean = true,
) {
    val shape = RoundedCornerShape(QQ3Shapes.Tile)
    Column(
        modifier
            .clip(shape)
            .let {
                if (glass) it.glassCardSurface(shape)
                else it.background(QQ3Colors.Surface)
            }
            .hairlineBorder(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (enabled) accent.copy(alpha = 0.12f) else QQ3Colors.SurfaceMuted
                ),
            contentAlignment = Alignment.Center,
        ) {
            QQ3Icon(
                icon,
                if (enabled) accent else QQ3Colors.Neutral,
                size = 20.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = QQ3Type.Label,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) QQ3Colors.Ink else QQ3Colors.InkSecondary,
            maxLines = 1,
        )
        if (stateText != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                stateText,
                fontSize = QQ3Type.Micro,
                color = QQ3Colors.InkSecondary,
                maxLines = 1,
            )
        }
    }
}

/** 圆形玻璃图标按钮：刷新、导航等浮在 Hero/地图上的小按钮。 */
@Composable
fun GlassIconButton(
    icon: IconKind,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = QQ3Colors.Ink,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    glass: Boolean = true,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .let {
                if (glass) it.glassCardSurface(CircleShape)
                else it.background(QQ3Colors.Surface)
            }
            .hairlineBorder(CircleShape)
            .clickable(enabled = enabled, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        QQ3Icon(
            icon,
            if (enabled) tint else QQ3Colors.Neutral,
            size = size * 0.45f,
        )
    }
}

/** 大号读数：数值 + 单位 + 标签，首页三列指标与电量卡共用。 */
@Composable
fun MetricValue(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    unit: String = "",
    valueColor: Color = QQ3Colors.Ink,
    emphasize: Boolean = false,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontSize = if (emphasize) QQ3Type.Metric else QQ3Type.PageTitle,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
            )
            if (unit.isNotEmpty()) {
                Text(
                    unit,
                    fontSize = QQ3Type.Meta,
                    color = valueColor,
                    modifier = Modifier.padding(bottom = 3.dp, start = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary, maxLines = 1)
    }
}

/**
 * 紧凑指标：标签在上、值在下，字号比 [MetricValue] / [SmallMetric] 更小。
 *
 * 用于把「续航 / CLTC」塞进电量百分比同一行：标签 11sp、值 14sp，
 * 配合适中横向间距，真机一行可容纳。
 */
@Composable
fun CompactMetric(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            label,
            fontSize = QQ3Type.Meta,
            color = QQ3Colors.InkSecondary,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 键值行：左侧标签、右侧值；值为 null 时显示「—」。 */
@Composable
fun KeyValueRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    valueColor: Color = QQ3Colors.Ink,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = QQ3Type.Label,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            value ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else valueColor,
            maxLines = 1,
        )
    }
}

/** 全宽主操作按钮：空调开关、保存等页面级动作。 */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = QQ3Colors.Accent,
    contentColor: Color = Color.White,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(if (enabled) containerColor else QQ3Colors.SurfaceMuted)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) contentColor else QQ3Colors.InkSecondary,
            maxLines = 1,
        )
    }
}

/** 发丝分隔线。 */
@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(QQ3Colors.Hairline.copy(alpha = 0.75f)),
    )
}

/**
 * Hero 渐变底：淡蓝 → 雾白，右上角一点暖光。
 *
 * 不是独立页面背景，而是放在顶部内容后面；子内容（车图、标题、
 * 锁状态胶囊）叠在上面。渐变底部直接落到页面画布色，避免出现一条
 * 硬边。
 */
@Composable
fun HeroGradient(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            QQ3Colors.HeroTop,
                            QQ3Colors.HeroMid,
                            QQ3Colors.HeroBottom,
                        ),
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            QQ3Colors.HeroWarm.copy(alpha = 0.9f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = size.minDimension * 0.85f,
                    ),
                )
            },
        content = content,
    )
}

/** 两列卡片之间的统一间距。 */
val CardGap: Dp = QQ3Spacing.md

/**
 * 统一弹窗外壳：白底、大圆角、无 Material 默认最小高度。
 *
 * 为什么不用 AlertDialog：Material3 AlertDialog 有 280dp 的最小高度，
 * 内容少时底部会留出一大块空白；参考图的弹窗是紧凑的圆角卡片。
 * 这里用 Dialog + 自绘卡片，内容高度随内容走。
 */
@Composable
fun QQ3Dialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = QQ3Spacing.lg)
                .clip(RoundedCornerShape(QQ3Shapes.Hero))
                .background(QQ3Colors.Surface)
                .hairlineBorder(RoundedCornerShape(QQ3Shapes.Hero))
                .padding(QQ3Spacing.lg),
            content = content,
        )
    }
}
