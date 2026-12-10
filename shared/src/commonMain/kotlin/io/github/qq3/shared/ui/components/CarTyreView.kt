package io.github.qq3.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type
import org.jetbrains.compose.resources.decodeToImageBitmap

/** 四轮位置，顺序与 VehicleSnapshot.tyreAlarms 一致：左前/右前/左后/右后。 */
enum class WheelPos(val label: String) {
    FRONT_LEFT("左前"),
    FRONT_RIGHT("右前"),
    REAR_LEFT("左后"),
    REAR_RIGHT("右后"),
}

/**
 * 车图 + 四轮胎压状态。
 *
 * 设计说明：官方只提供**一张侧面图**，侧视只能看到近侧两个轮子，
 * 无法在图上准确标出四个轮子。因此：
 * - 上方用侧面图做车辆视觉主体（不叠加错位标记）
 * - 下方用**俯视示意图**准确表达四个轮子的位置与状态
 *
 * 重要：QQ3 只上报 `*TyreLowCall` 告警标志，**没有胎压数值**，
 * 因此只表达「正常 / 告警 / 未知」三态，不编造 bar 值。
 */
@Composable
fun CarTyreView(
    carImageBytes: ByteArray?,
    tyreAlarms: List<Boolean?>,
    modifier: Modifier = Modifier,
) {
    var selected by remember { mutableStateOf<Int?>(null) }

    Column(modifier) {
        // ---- 侧面图 ----
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2.625f),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = remember(carImageBytes) {
                carImageBytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "车辆外观",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(QQ3Colors.AccentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Q", fontSize = QQ3Type.Display, fontWeight = FontWeight.Bold, color = QQ3Colors.Accent)
                }
            }
        }

        Spacer(Modifier.height(QQ3Spacing.md))

        // ---- 俯视四轮示意图 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopViewTyreDiagram(
                tyreAlarms = tyreAlarms,
                selected = selected,
                onSelect = { selected = if (selected == it) null else it },
                modifier = Modifier.size(width = 78.dp, height = 118.dp),
            )

            // 右侧：四轮状态清单
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
                ) {
                    TyreChip(WheelPos.FRONT_LEFT, tyreAlarms.getOrNull(0), selected == 0,
                        Modifier.weight(1f)) { selected = if (selected == 0) null else 0 }
                    TyreChip(WheelPos.FRONT_RIGHT, tyreAlarms.getOrNull(1), selected == 1,
                        Modifier.weight(1f)) { selected = if (selected == 1) null else 1 }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
                ) {
                    TyreChip(WheelPos.REAR_LEFT, tyreAlarms.getOrNull(2), selected == 2,
                        Modifier.weight(1f)) { selected = if (selected == 2) null else 2 }
                    TyreChip(WheelPos.REAR_RIGHT, tyreAlarms.getOrNull(3), selected == 3,
                        Modifier.weight(1f)) { selected = if (selected == 3) null else 3 }
                }
            }
        }
    }
}

/** 单个轮胎的状态标签 */
@Composable
private fun TyreChip(
    pos: WheelPos,
    state: Boolean?,
    highlighted: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val (text, color) = when (state) {
        true -> "告警" to QQ3Colors.Danger
        false -> "正常" to QQ3Colors.Success
        null -> "未知" to QQ3Colors.Neutral
    }
    Row(
        modifier
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(if (highlighted) QQ3Colors.AccentSoft else QQ3Colors.SurfaceMuted)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.size(4.dp))
        Text(pos.label, fontSize = QQ3Type.Micro, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.weight(1f))
        // 状态值是这一格的主信息，比位置标签高一档
        Text(text, fontSize = QQ3Type.Label, fontWeight = FontWeight.Medium, color = color)
    }
}

/**
 * 俯视示意图：车身轮廓 + 四个轮子。
 *
 * 车头朝上。四个轮子按真实位置摆放，颜色表达告警状态。
 */
@Composable
private fun TopViewTyreDiagram(
    tyreAlarms: List<Boolean?>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height

        // 车身
        drawRoundRect(
            color = QQ3Colors.SurfaceMuted,
            topLeft = Offset(w * 0.28f, h * 0.04f),
            size = Size(w * 0.44f, h * 0.92f),
            cornerRadius = CornerRadius(w * 0.16f),
        )
        drawRoundRect(
            color = QQ3Colors.Neutral.copy(alpha = 0.45f),
            topLeft = Offset(w * 0.28f, h * 0.04f),
            size = Size(w * 0.44f, h * 0.92f),
            cornerRadius = CornerRadius(w * 0.16f),
            style = Stroke(width = 1.2f),
        )

        // 车头指示（挡风玻璃方向）
        drawRoundRect(
            color = QQ3Colors.Accent.copy(alpha = 0.10f),
            topLeft = Offset(w * 0.34f, h * 0.10f),
            size = Size(w * 0.32f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.10f),
        )

        // 四个轮子
        val wheelW = w * 0.16f
        val wheelH = h * 0.18f
        val positions = listOf(
            Offset(w * 0.10f, h * 0.16f),  // 左前
            Offset(w * 0.74f, h * 0.16f),  // 右前
            Offset(w * 0.10f, h * 0.62f),  // 左后
            Offset(w * 0.74f, h * 0.62f),  // 右后
        )
        positions.forEachIndexed { i, pos ->
            val state = tyreAlarms.getOrNull(i)
            val color = when (state) {
                true -> QQ3Colors.Danger
                false -> QQ3Colors.Success
                null -> QQ3Colors.Neutral
            }
            // 选中时加光环
            if (selected == i) {
                drawCircle(
                    color = QQ3Colors.Accent.copy(alpha = 0.22f),
                    radius = wheelH * 0.78f,
                    center = Offset(pos.x + wheelW / 2, pos.y + wheelH / 2),
                )
            }
            drawRoundRect(
                color = color.copy(alpha = 0.85f),
                topLeft = pos,
                size = Size(wheelW, wheelH),
                cornerRadius = CornerRadius(wheelW * 0.35f),
            )
        }
    }
}
