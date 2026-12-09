package io.github.qq3.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.VehicleSnapshot

/** 未知值统一显示为 "—"，绝不猜测成 0 或"正常"。 */
private const val UNKNOWN = "—"

fun Int?.orUnknown(): String = this?.toString() ?: UNKNOWN

@Composable
fun BatteryCard(snapshot: VehicleSnapshot, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (snapshot.online == true) Color(0xFF34C759) else Color(0xFF9E9E9E))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (snapshot.online) {
                        true -> "车辆在线"
                        false -> "车辆离线"
                        null -> "在线状态未知"
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = snapshot.dataTime ?: UNKNOWN,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = snapshot.batteryPercent.orUnknown(),
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "%",
                    fontSize = 22.sp,
                    modifier = Modifier.padding(bottom = 10.dp, start = 2.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                MetricItem("综合续航", snapshot.rangeKm?.let { "$it km" } ?: UNKNOWN)
                MetricItem("CLTC", snapshot.rangeCltcKm?.let { "$it km" } ?: UNKNOWN)
                MetricItem("总里程", snapshot.odometerKm?.let { "${it.toInt()} km" } ?: UNKNOWN)
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    Column {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun StatusCard(snapshot: VehicleSnapshot, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("车辆状态", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            StatusRow("门锁", when (snapshot.doorLocked) {
                true -> "已锁"
                false -> "已解锁"
                null -> UNKNOWN
            })
            StatusRow("车门", when (snapshot.doorsClosed) {
                true -> "全关"
                false -> "未全关"
                null -> UNKNOWN
            })
            StatusRow("车窗", when (snapshot.windowsClosed) {
                true -> "全关"
                false -> "未全关"
                null -> UNKNOWN
            })
            StatusRow("空调", when (snapshot.airOn) {
                true -> "开启"
                false -> "关闭"
                null -> UNKNOWN
            })
            StatusRow("前备箱", when (snapshot.hoodClosed) {
                true -> "关闭"
                false -> "开启"
                null -> UNKNOWN
            })
            StatusRow("充电枪", when (snapshot.chargeGunPlugged) {
                true -> "已插入"
                false -> "未插入"
                null -> UNKNOWN
            })
            StatusRow("电池温度", snapshot.batteryTemperature?.let { "$it ℃" } ?: UNKNOWN)
            StatusRow("胎压告警", when (snapshot.tyreWarning) {
                true -> "有告警"
                false -> "正常"
                null -> UNKNOWN
            })
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
