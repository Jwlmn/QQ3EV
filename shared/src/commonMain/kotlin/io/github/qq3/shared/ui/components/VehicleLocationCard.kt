package io.github.qq3.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.GeoCoord
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 首页/安全页的紧凑「当前位置」卡。
 *
 * 不加载真实地图：只画一层很淡的装饰性路网与绿色定位点，避免在卡片里
 * 再放一个 WebView（手势冲突、性能、首屏加载都不可控）。真实地图在
 * 点击后进入的当前位置二级页里展示。
 *
 * 卡片信息与截图一致：
 * - 左上：车辆在线/离线状态；
 * - 下方：天地图完整地址，最多两行，超出省略；地址未就绪时回退坐标；
 * - 右上：圆形导航箭头；
 * - 背景：淡地图纹理 + 绿色定位点。
 */
@Composable
fun VehicleLocationCard(
    snapshot: VehicleSnapshot,
    address: String?,
    addressLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(QQ3Shapes.Card)
    val statusText = when (snapshot.online) {
        true -> "车辆在线"
        false -> "车辆离线"
        null -> "车辆状态未知"
    }
    val addressText = when {
        address != null -> address
        addressLoading -> "正在解析位置…"
        snapshot.latitude != null && snapshot.longitude != null ->
            "${GeoCoord.formatCoord(snapshot.latitude)}, ${GeoCoord.formatCoord(snapshot.longitude)}"
        else -> "车辆暂未定位"
    }

    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .glassCardSurface(shape)
            .hairlineBorder(shape)
            .clickable(onClickLabel = "查看当前位置", onClick = onClick),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawDecorativeMap()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(QQ3Spacing.md),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        statusText,
                        fontSize = QQ3Type.Value,
                        fontWeight = FontWeight.Bold,
                        color = QQ3Colors.Ink,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(QQ3Spacing.xs))
                    Text(
                        addressText,
                        fontSize = QQ3Type.Label,
                        color = QQ3Colors.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(QQ3Spacing.sm))
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(QQ3Colors.Surface.copy(alpha = 0.88f))
                        .hairlineBorder(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    QQ3Icon(IconKind.Navigate, QQ3Colors.Accent, size = 18.dp)
                }
            }
        }
    }
}

/**
 * 装饰性淡地图：浅色街区 + 道路 + 绿色定位点。
 *
 * 这是纯视觉纹理，不代表真实道路/坐标；真实地图只在二级页展示。
 * 画在内容下层，顶部叠一层白色渐变保证状态与地址的可读性。
 */
private fun DrawScope.drawDecorativeMap() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val blockColor = QQ3Colors.Neutral.copy(alpha = 0.10f)
    val roadColor = QQ3Colors.Neutral.copy(alpha = 0.18f)
    val corner = CornerRadius(4.dp.toPx())

    // 街区色块
    drawRoundRect(
        color = blockColor,
        topLeft = Offset(w * 0.06f, h * 0.40f),
        size = Size(w * 0.22f, h * 0.18f),
        cornerRadius = corner,
    )
    drawRoundRect(
        color = blockColor,
        topLeft = Offset(w * 0.38f, h * 0.52f),
        size = Size(w * 0.18f, h * 0.16f),
        cornerRadius = corner,
    )
    drawRoundRect(
        color = blockColor,
        topLeft = Offset(w * 0.68f, h * 0.30f),
        size = Size(w * 0.24f, h * 0.18f),
        cornerRadius = corner,
    )
    drawRoundRect(
        color = blockColor,
        topLeft = Offset(w * 0.72f, h * 0.62f),
        size = Size(w * 0.20f, h * 0.16f),
        cornerRadius = corner,
    )

    // 道路
    drawLine(
        color = roadColor,
        start = Offset(0f, h * 0.78f),
        end = Offset(w * 0.56f, h * 0.46f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = roadColor,
        start = Offset(w * 0.30f, 0f),
        end = Offset(w * 0.45f, h * 0.46f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = roadColor,
        start = Offset(w * 0.62f, 0f),
        end = Offset(w * 0.72f, h * 0.56f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = roadColor,
        start = Offset(0f, h * 0.56f),
        end = Offset(w, h * 0.40f),
        strokeWidth = 1.5.dp.toPx(),
        cap = StrokeCap.Round,
    )

    // 顶部白色渐隐，保证文字可读；不盖住下方的定位点
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                QQ3Colors.Surface.copy(alpha = 0.86f),
                QQ3Colors.Surface.copy(alpha = 0.40f),
                Color.Transparent,
            ),
            startY = 0f,
            endY = h * 0.62f,
        ),
    )

    // 绿色定位点 + 引线
    val pin = Offset(w * 0.56f, h * 0.66f)
    drawLine(
        color = QQ3Colors.Success.copy(alpha = 0.35f),
        start = Offset(w * 0.34f, h),
        end = pin,
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = QQ3Colors.Success.copy(alpha = 0.18f),
        radius = 16.dp.toPx(),
        center = pin,
    )
    drawCircle(
        color = Color.White,
        radius = 8.dp.toPx(),
        center = pin,
    )
    drawCircle(
        color = QQ3Colors.Success,
        radius = 3.5.dp.toPx(),
        center = pin,
    )
}
