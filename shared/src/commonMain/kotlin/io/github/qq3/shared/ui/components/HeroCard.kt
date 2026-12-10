package io.github.qq3.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val UNKNOWN = "—"

/**
 * Hero 车辆卡：车图 + 四联指标。
 *
 * 车图用官方下发的透明 PNG（`carImageUrl`），加载失败时降级为
 * 一个带「Q」字样的占位块，不显示空白区域。
 */
@Composable
fun HeroCard(
    snapshot: VehicleSnapshot,
    carImageBytes: ByteArray?,
    modifier: Modifier = Modifier,
    nowMillis: Long = 0L,
    /** 首页概览隐藏里程，完整数据在「车辆状态」页 */
    showOdometer: Boolean = true,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            .padding(QQ3Spacing.md),
    ) {
        // ---- 车图区 ----
        // 官方车型图为 1260×480（约 2.625:1）。用 AspectRatio 让容器比例贴合图片，
        // 避免之前固定 150dp 高导致 ContentScale.Fit 产生上下留白。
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
                // 降级占位：用 Q 字呼应车型标识
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(QQ3Colors.AccentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Q",
                        fontSize = QQ3Type.Display,
                        fontWeight = FontWeight.Bold,
                        color = QQ3Colors.Accent,
                    )
                }
            }
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 四联指标 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            MetricCell(
                value = snapshot.batteryPercent?.toString() ?: UNKNOWN,
                unit = "%",
                label = "电量",
                valueColor = batteryColor(snapshot.batteryPercent),
                emphasize = true,
            )
            Divider()
            MetricCell(
                value = snapshot.rangeKm?.toString() ?: UNKNOWN,
                unit = "km",
                label = "续航",
            )
            if (showOdometer) {
                Divider()
                MetricCell(
                    value = snapshot.odometerKm?.let { "${it.toInt()}" } ?: UNKNOWN,
                    unit = "km",
                    label = "里程",
                )
            }
            Divider()
            MetricCell(
                value = when (snapshot.doorLocked) {
                    true -> "已锁"
                    false -> "未锁"
                    null -> UNKNOWN
                },
                unit = "",
                label = "车锁",
                valueColor = when (snapshot.doorLocked) {
                    true -> QQ3Colors.Success
                    false -> QQ3Colors.Warning
                    null -> QQ3Colors.InkSecondary
                },
            )
        }

        // ---- 数据时效 ----
        // 自用场景：不做告警式提示，只在数据偏旧时用极小号灰字标出分钟数。
        // 保留是因为车况常是旧快照，完全不标会让人误当成实时状态。
        val age = if (nowMillis > 0) snapshot.minutesSinceUpdate(nowMillis) else null
        if (age != null && age >= 30) {
            Spacer(Modifier.height(QQ3Spacing.xs))
            Text(
                text = "数据 $age 分钟前",
                fontSize = QQ3Type.Micro,
                color = QQ3Colors.InkSecondary.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .width(1.dp)
            .height(36.dp)
            .background(QQ3Colors.SurfaceMuted),
    )
}

@Composable
private fun MetricCell(
    value: String,
    unit: String,
    label: String,
    valueColor: Color = QQ3Colors.Ink,
    emphasize: Boolean = false,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontSize = if (emphasize) QQ3Type.Metric else QQ3Type.PageTitle,
                fontWeight = FontWeight.Bold,
                color = valueColor,
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    fontSize = QQ3Type.Meta,
                    color = valueColor,
                    modifier = Modifier.padding(bottom = 3.dp, start = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
    }
}

/** 电量颜色：>50% 绿、>20% 橙、其余红；未知为灰。 */
internal fun batteryColor(percent: Int?): Color = when {
    percent == null -> QQ3Colors.InkSecondary
    percent > 50 -> QQ3Colors.BatteryHigh
    percent > 20 -> QQ3Colors.BatteryMid
    else -> QQ3Colors.BatteryLow
}
