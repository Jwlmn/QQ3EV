package io.github.qq3.shared.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 车辆状态网格。
 *
 * 每个格子表达「图标 + 状态点 + 标签」。
 * 状态点三态：正常(绿) / 需注意(橙) / 未知(灰)——
 * 未知绝不显示成"正常"，这是本项目一贯的原则。
 */
@Composable
fun StatusGrid(
    snapshot: VehicleSnapshot,
    modifier: Modifier = Modifier,
) {
    val items = buildList {
        add(StatusItem(IconKind.Car, "车门", triState(
            snapshot.doorsClosed, trueText = "已关", falseText = "未关"
        )))
        add(StatusItem(IconKind.Window, "车窗", triState(
            snapshot.windowsClosed, trueText = "已关", falseText = "未关"
        )))
        add(StatusItem(IconKind.Snowflake, "空调", triState(
            snapshot.airOn, trueText = "开启", falseText = "关闭"
        )))
        add(StatusItem(IconKind.Hood, "前备箱", triState(
            snapshot.hoodClosed, trueText = "关闭", falseText = "开启"
        )))
        add(StatusItem(IconKind.Plug, "充电枪", triState(
            snapshot.chargeGunPlugged, trueText = "已插", falseText = "未插"
        )))
        add(StatusItem(IconKind.Tyre, "胎压", tyreState(snapshot.tyreWarning)))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .padding(QQ3Spacing.md),
    ) {
        Text(
            "车辆状态",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.md))

        items.chunked(3).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            ) {
                row.forEach { item ->
                    StatusCell(item, Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(QQ3Spacing.sm))
        }

        // 电池温度单独一行（数值型，不适合网格）
        snapshot.batteryTemperature?.let { temp ->
            Spacer(Modifier.height(QQ3Spacing.xs))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QQ3Icon(IconKind.Thermometer, QQ3Colors.InkSecondary, size = 16.dp)
                Spacer(Modifier.size(6.dp))
                Text("电池温度", fontSize = 12.sp, color = QQ3Colors.InkSecondary)
                Spacer(Modifier.weight(1f))
                Text(
                    "$temp ℃",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = tempColor(temp),
                )
            }
        }
    }
}

private data class StatusItem(
    val icon: IconKind,
    val label: String,
    val stateText: String,
    val stateColor: Color,
)

@Composable
private fun StatusCell(item: StatusItem, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(QQ3Colors.CreamSoft)
            .padding(vertical = QQ3Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        QQ3Icon(item.icon, QQ3Colors.InkSecondary, size = 20.dp)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(item.stateColor),
            )
            Spacer(Modifier.size(3.dp))
            Text(item.stateText, fontSize = 10.sp, color = QQ3Colors.Ink)
        }
        Text(item.label, fontSize = 9.sp, color = QQ3Colors.InkSecondary)
    }
}

/** 三态转换：null → 未知。 */
private fun triState(
    value: Boolean?,
    trueText: String,
    falseText: String,
): Triple<String, Color, Color> = when (value) {
    true -> Triple(trueText, QQ3Colors.Success, QQ3Colors.Success)
    false -> Triple(falseText, QQ3Colors.Warning, QQ3Colors.Warning)
    null -> Triple("未知", QQ3Colors.Neutral, QQ3Colors.InkSecondary)
}

private fun StatusItem(
    icon: IconKind,
    label: String,
    state: Triple<String, Color, Color>,
) = StatusItem(icon, label, state.first, state.second)

/**
 * 胎压状态。
 *
 * 重要：QQ3 只上报告警标志（`*TyreLowCall`），**没有具体 bar 数值**。
 * 因此这里只表达「正常 / 告警 / 未知」，不编造压力值。
 */
private fun tyreState(warning: Boolean?): Triple<String, Color, Color> = when (warning) {
    true -> Triple("告警", QQ3Colors.Danger, QQ3Colors.Danger)
    false -> Triple("正常", QQ3Colors.Success, QQ3Colors.Success)
    null -> Triple("未知", QQ3Colors.Neutral, QQ3Colors.InkSecondary)
}

private fun tempColor(temp: Double): Color = when {
    temp < 0 -> QQ3Colors.QQBlue
    temp > 45 -> QQ3Colors.Danger
    temp > 35 -> QQ3Colors.Warning
    else -> QQ3Colors.Success
}
