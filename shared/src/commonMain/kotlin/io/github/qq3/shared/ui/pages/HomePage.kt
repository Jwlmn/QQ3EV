package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.CarTyreView
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 爱车（首页）：纯展示。
 *
 * 不承载任何操作入口——所有功能通过底部导航直达。
 * 内容：车图 + 四轮胎压状态 + 电量/续航/车锁三项概括信息。
 */
@Composable
fun HomePage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    carImageBytes: ByteArray?,
    loading: Boolean,
    message: String?,
    nowMillis: Long,
    onRefresh: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 顶栏 ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        // name 是用户在官方 App 里给车取的名字，优先展示
                        vehicle.name ?: vehicle.model ?: "我的 QQ3",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = QQ3Colors.Ink,
                    )
                    Spacer(Modifier.size(6.dp))
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (snapshot.online == true) QQ3Colors.Success
                                else QQ3Colors.Neutral
                            ),
                    )
                }
                Text(
                    text = when (snapshot.online) {
                        true -> "在线 · ${vehicle.maskedVin}"
                        false -> "离线 · ${vehicle.maskedVin}"
                        null -> vehicle.maskedVin
                    },
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefresh, enabled = !loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QQ3Icon(
                        IconKind.Refresh,
                        if (loading) QQ3Colors.InkSecondary else QQ3Colors.QQBlue,
                        size = 16.dp,
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        if (loading) "刷新中" else "刷新",
                        fontSize = 13.sp,
                        color = if (loading) QQ3Colors.InkSecondary else QQ3Colors.QQBlue,
                    )
                }
            }
        }

        // ---- 车图 + 四轮胎压 ----
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
        ) {
            CarTyreView(
                carImageBytes = carImageBytes,
                tyreAlarms = snapshot.tyreAlarms,
            )
        }

        // ---- 三项概括信息 ----
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(vertical = QQ3Spacing.md),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SummaryCell(
                value = snapshot.batteryPercent?.toString() ?: "—",
                unit = "%",
                label = "电量",
                valueColor = batteryColor(snapshot.batteryPercent),
                emphasize = true,
            )
            CellDivider()
            SummaryCell(
                value = snapshot.rangeKm?.toString() ?: "—",
                unit = "km",
                label = "续航",
            )
            CellDivider()
            SummaryCell(
                value = when (snapshot.doorLocked) {
                    true -> "已锁"
                    false -> "未锁"
                    null -> "—"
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
        val age = if (nowMillis > 0) snapshot.minutesSinceUpdate(nowMillis) else null
        if (age != null && age >= 30) {
            Text(
                text = "数据 $age 分钟前",
                fontSize = 10.sp,
                color = QQ3Colors.InkSecondary.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }

        message?.let {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .background(QQ3Colors.QQBlueSoft)
                    .padding(QQ3Spacing.md),
            ) {
                Text(it, fontSize = 12.sp, color = QQ3Colors.QQBlueDark)
            }
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}

@Composable
private fun CellDivider() {
    Box(
        Modifier
            .size(width = 1.dp, height = 36.dp)
            .background(QQ3Colors.CreamSoft),
    )
}

@Composable
private fun SummaryCell(
    value: String,
    unit: String,
    label: String,
    valueColor: androidx.compose.ui.graphics.Color = QQ3Colors.Ink,
    emphasize: Boolean = false,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontSize = if (emphasize) 28.sp else 20.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
            )
            if (unit.isNotEmpty()) {
                Text(
                    unit,
                    fontSize = 11.sp,
                    color = valueColor,
                    modifier = Modifier.padding(bottom = 3.dp, start = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = QQ3Colors.InkSecondary)
    }
}

/** 电量颜色：>50% 绿、>20% 橙、其余红；未知为灰。 */
private fun batteryColor(percent: Int?): androidx.compose.ui.graphics.Color = when {
    percent == null -> QQ3Colors.InkSecondary
    percent > 50 -> QQ3Colors.BatteryHigh
    percent > 20 -> QQ3Colors.BatteryMid
    else -> QQ3Colors.BatteryLow
}
