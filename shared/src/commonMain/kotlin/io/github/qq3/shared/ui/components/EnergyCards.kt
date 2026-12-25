package io.github.qq3.shared.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 首页续航摘要：电量 / 续航 / CLTC 三列。
 *
 * 参考图是「综合续航 / 纯电续航 / 燃油续航」，QQ3 是纯电车型，
 * 没有燃油续航，因此改成三列纯电口径。
 */
@Composable
fun EnergySummaryCard(
    snapshot: VehicleSnapshot,
    modifier: Modifier = Modifier,
) {
    val battery = snapshot.batteryPercent
    val batteryTint = batteryColor(battery)
    SurfaceCard(modifier = modifier) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetricValue(
                value = battery?.toString() ?: "—",
                unit = if (battery == null) "" else "%",
                label = "电量",
                valueColor = batteryTint,
                emphasize = true,
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            MetricValue(
                value = snapshot.rangeKm?.toString() ?: "—",
                unit = if (snapshot.rangeKm == null) "" else "km",
                label = "续航",
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            MetricValue(
                value = snapshot.rangeCltcKm?.toString() ?: "—",
                unit = if (snapshot.rangeCltcKm == null) "" else "km",
                label = "CLTC",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(36.dp)
            .background(QQ3Colors.SurfaceMuted),
    )
}

/**
 * 首页充电摘要卡：状态胶囊 + 大号电量 + 电量条 + 电压/电流/功率。
 *
 * 只使用 QQ3 实车验证过的字段：
 * - 充电中/未充电/未知来自 `chargingFlag`；
 * - 电池电压/电流/功率来自电池端读数，未上电时为 null，显示「—」；
 * - 剩余充满只在充电中展示，未充电不显示残留值。
 *
 * 没有「已充入电量」字段，因此不画这一项；点整卡进入充电管理二级页。
 */
@Composable
fun ChargingSummaryCard(
    snapshot: VehicleSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val battery = snapshot.batteryPercent
    val batteryTint = batteryColor(battery)
    val charging = snapshot.charging
    val statusText = when (charging) {
        true -> "充电中"
        false -> "未在充电"
        null -> "状态未知"
    }
    val statusColor = when (charging) {
        true -> QQ3Colors.Success
        false -> QQ3Colors.InkSecondary
        null -> QQ3Colors.Neutral
    }
    val remain = snapshot.fastChargeRemainMinutes ?: snapshot.chargeRemainMinutes
    val gunText = when (snapshot.chargeGunPlugged) {
        true -> "充电枪已插入"
        false -> "充电枪未插入"
        null -> "充电枪状态未知"
    }

    SurfaceCard(
        modifier = modifier.clickable(onClickLabel = "打开充电管理", onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "充电",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
            )
            Spacer(Modifier.width(QQ3Spacing.sm))
            StatusPill(text = statusText, color = statusColor)
            Spacer(Modifier.weight(1f))
            Text(
                "详情",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.Accent,
            )
            Spacer(Modifier.width(2.dp))
            QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 16.dp)
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    battery?.toString() ?: "—",
                    fontSize = QQ3Type.Display,
                    fontWeight = FontWeight.Bold,
                    color = batteryTint,
                )
                if (battery != null) {
                    Text(
                        "%",
                        fontSize = QQ3Type.Value,
                        color = batteryTint,
                        modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                if (charging == true && remain != null) {
                    Text(
                        "剩余充满 ${formatRemain(remain)}",
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.Success,
                        maxLines = 1,
                    )
                }
                Text(
                    gunText,
                    fontSize = QQ3Type.Micro,
                    color = QQ3Colors.InkSecondary,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(QQ3Spacing.sm))
        QQ3ProgressBar(
            progress = battery?.let { it.coerceIn(0, 100) / 100f },
            color = batteryTint,
            height = 8.dp,
        )

        Spacer(Modifier.height(QQ3Spacing.md))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            SmallMetric(
                label = "电池电压",
                value = snapshot.batteryVoltage?.let { formatVoltage(it) },
                modifier = Modifier.weight(1f),
            )
            SmallMetric(
                label = "电池电流",
                value = snapshot.batteryCurrent?.let { formatCurrent(it) },
                modifier = Modifier.weight(1f),
            )
            SmallMetric(
                label = "电池功率",
                value = snapshot.batteryPowerKw?.let { formatPower(it) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 卡内小指标：标签在上、值在下；值未知显示「—」。 */
@Composable
private fun SmallMetric(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            label,
            fontSize = QQ3Type.Micro,
            color = QQ3Colors.InkSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
            maxLines = 1,
        )
    }
}

/** 电量颜色：>50% 绿、>20% 橙、其余红；未知为灰。 */
internal fun batteryColor(percent: Int?): Color = when {
    percent == null -> QQ3Colors.InkSecondary
    percent > 50 -> QQ3Colors.BatteryHigh
    percent > 20 -> QQ3Colors.BatteryMid
    else -> QQ3Colors.BatteryLow
}
