package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.StatusGrid
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 车辆状态页：完整状态网格 + 明细指标。
 *
 * 这里展示首页放不下的细节（里程、CLTC、电池温度、充电状态、坐标）。
 */
@Composable
fun StatusPage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    nowMillis: Long,
    onBack: () -> Unit,
    onOpenTrip: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(
            title = "车辆状态",
            subtitle = snapshot.dataTime?.let { "数据时间 $it" } ?: "数据时间未知",
            onBack = onBack,
        )

        // 数据时效：只在偏旧时用灰字标出，不做告警样式。
        // 状态页本身已显示「数据时间」，这里只补一个相对时长便于判断。
        val age = if (nowMillis > 0) snapshot.minutesSinceUpdate(nowMillis) else null
        if (age != null && age >= 30) {
            Text(
                "数据约 $age 分钟前",
                fontSize = 11.sp,
                color = QQ3Colors.InkSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SectionTitle("开关状态")
        StatusGrid(snapshot)

        SectionTitle("里程与电量")
        DetailCard {
            DetailRow("动力电池电量", snapshot.batteryPercent?.let { "$it %" })
            DetailRow("综合续航", snapshot.rangeKm?.let { "$it km" })
            DetailRow("CLTC 续航", snapshot.rangeCltcKm?.let { "$it km" })
            DetailRow("累计里程", snapshot.odometerKm?.let { "${it.toInt()} km" })
            DetailRow("电池温度", snapshot.batteryTemperature?.let { "$it ℃" })
        }

        SectionTitle("充电")
        DetailCard {
            DetailRow(
                "充电枪",
                when (snapshot.chargeGunPlugged) {
                    true -> "已插入"
                    false -> "未插入"
                    null -> null
                },
            )
            DetailRow(
                "充电状态",
                when (snapshot.charging) {
                    true -> "充电中"
                    false -> "未充电"
                    null -> null
                },
            )
        }

        SectionTitle("记录")
        io.github.qq3.shared.ui.components.EntryRow(
            icon = io.github.qq3.shared.ui.components.IconKind.Location,
            title = "行驶记录",
            summary = "最近行程与记录日期",
            onClick = onOpenTrip,
        )

        SectionTitle("车辆")
        DetailCard {
            DetailRow("名称", vehicle.name)
            DetailRow("车型", vehicle.model)
            DetailRow("VIN", vehicle.maskedVin)
            DetailRow(
                "在线状态",
                when (snapshot.online) {
                    true -> "在线"
                    false -> "离线"
                    null -> null
                },
            )
            DetailRow(
                "驻车状态",
                when (snapshot.parking) {
                    true -> "驻车中"
                    false -> "非驻车"
                    null -> null
                },
            )
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .padding(QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) { content() }
}

/**
 * 明细行。
 *
 * [value] 为 null 时显示「—」——未知绝不显示成 0 或"正常"。
 */
@Composable
private fun DetailRow(label: String, value: String?) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            value ?: "—",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
        )
    }
}
