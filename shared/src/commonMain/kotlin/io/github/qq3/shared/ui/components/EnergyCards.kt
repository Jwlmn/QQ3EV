package io.github.qq3.shared.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
 * 首页「充电与续航」摘要卡：状态胶囊 + 大号电量 + 同行续航/CLTC +
 * 电量条 + 电池温度/电压/电流/功率。
 *
 * 内容与二级页「电量」卡共用 [BatterySummaryContent]，保证两处布局一致。
 * 点整卡进入「充电与续航」二级页。
 */
@Composable
fun ChargingSummaryCard(
    snapshot: VehicleSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SurfaceCard(
        modifier = modifier.clickable(onClickLabel = "打开充电与续航", onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "充电与续航",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
            )
            Spacer(Modifier.width(QQ3Spacing.sm))
            ChargingStatusPill(snapshot)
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
        BatterySummaryContent(snapshot)
    }
}

/** 充电状态胶囊：首页与二级电量卡共用。 */
@Composable
internal fun ChargingStatusPill(snapshot: VehicleSnapshot) {
    val statusText = when (snapshot.charging) {
        true -> "充电中"
        false -> "未在充电"
        null -> "状态未知"
    }
    val statusColor = when (snapshot.charging) {
        true -> QQ3Colors.Success
        false -> QQ3Colors.InkSecondary
        null -> QQ3Colors.Neutral
    }
    StatusPill(text = statusText, color = statusColor)
}

/**
 * 电量摘要内容：首页与二级「电量」卡共用。
 *
 * 电量百分比与续航/CLTC 同行，右侧保留充电枪与剩余时间；
 * 下方电量条后，电池温度/电压/电流/功率以「上标签、下数值」四列同行展示。
 */
@Composable
internal fun BatterySummaryContent(snapshot: VehicleSnapshot) {
    val battery = snapshot.batteryPercent
    val batteryTint = batteryColor(battery)
    val charging = snapshot.charging
    val remain = snapshot.fastChargeRemainMinutes ?: snapshot.chargeRemainMinutes
    val gunText = when (snapshot.chargeGunPlugged) {
        true -> "充电枪已插入"
        false -> "充电枪未插入"
        null -> "充电枪状态未知"
    }

    Column(Modifier.fillMaxWidth()) {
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
            Spacer(Modifier.width(12.dp))
            CompactMetric(
                label = "续航",
                value = snapshot.rangeKm?.let { "$it km" },
            )
            Spacer(Modifier.width(12.dp))
            CompactMetric(
                label = "CLTC",
                value = snapshot.rangeCltcKm?.let { "$it km" },
            )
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
                label = "电池温度",
                // 休眠期间上报的是上次唤醒时的旧值，不当成当前温度显示
                value = snapshot.currentBatteryTemperature?.let { "$it ℃" },
                modifier = Modifier.weight(1f),
            )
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
