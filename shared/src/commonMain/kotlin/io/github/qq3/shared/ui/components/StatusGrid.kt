package io.github.qq3.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 开关状态的五个车身条目：车门 / 车窗 / 空调 / 前备箱 / 充电枪。
 *
 * 文案与配色只在这里定义一次，由首页的 [SwitchStateRow] 使用。
 * 胎压不在此列：首页紧邻的四轮胎压行比汇总格更细，不重复。
 *
 * 原这里的 3×2 大格子 [StatusGrid]（带图标、独立成卡）只服务于状态页，
 * 状态页于 2026-12-12 删除后已无调用方，一并移除。
 */
private fun switchItems(snapshot: VehicleSnapshot): List<StatusItem> = listOf(
    StatusItem("车门", triState(
        snapshot.doorsClosed, trueText = "已关", falseText = "未关"
    )),
    StatusItem("车窗", windowState(snapshot.windowMode)),
    StatusItem("空调", triState(
        snapshot.airOn, trueText = "开启", falseText = "关闭"
    )),
    StatusItem("前备箱", triState(
        snapshot.hoodClosed, trueText = "关闭", falseText = "开启"
    )),
    StatusItem("充电枪", triState(
        snapshot.chargeGunPlugged, trueText = "已插", falseText = "未插"
    )),
)

/**
 * 开关状态行（首页用）：一行五格，「● 标签 / 状态」。
 *
 * 首页一屏要放下车图、读数、胎压和地图，所以这里不带图标、不自带卡片，
 * 由调用方放进现有卡片的一行里。
 * 格子样式与胎压行一致（见 [StateCell]），三行并排格子才是同一种语言。
 */
@Composable
fun SwitchStateRow(
    snapshot: VehicleSnapshot,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        switchItems(snapshot).forEach { item ->
            StateCell(
                label = item.label,
                text = item.stateText,
                color = item.stateColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private data class StatusItem(
    val label: String,
    val stateText: String,
    val stateColor: Color,
)

/** 由三态结果构造条目：三态函数返回「文字 / 颜色」二元组或三元组，这里统一拆开。 */
private fun StatusItem(
    label: String,
    state: Triple<String, Color, Color>,
) = StatusItem(label, state.first, state.second)

/**
 * 车窗状态：四档（已关 / 留缝 / 已开 / 未知）。
 *
 * 2026-12-11 实车核实四门 `*WindowState`（2=关、1=留缝、3=全开）之后，
 * 这里才能从「已关 / 未关」两态扩到三档——此前留缝与全开在车况里无法区分，
 * 显示「未关」是当时唯一诚实的说法。
 *
 * 颜色只分两档语义：「已关」是常态（绿），「留缝 / 已开」都是窗未关
 * （橙，与车门「未关」一致）。不给留缝单独配色——留缝并不比全开更安全，
 * 它只是缝小一点，用两种颜色会暗示「留缝不用管」。
 *
 * [WindowMode.Transition] 显示「切换中」：那是动作进行中四窗码值不一致，
 * 此时报告任何具体档位都是错的。
 */
private fun windowState(mode: WindowMode): Triple<String, Color, Color> = when (mode) {
    WindowMode.Closed -> Triple("已关", QQ3Colors.Success, QQ3Colors.Success)
    WindowMode.Vent -> Triple("留缝", QQ3Colors.Warning, QQ3Colors.Warning)
    WindowMode.Open -> Triple("已开", QQ3Colors.Warning, QQ3Colors.Warning)
    WindowMode.Transition -> Triple("切换中", QQ3Colors.Neutral, QQ3Colors.InkSecondary)
    WindowMode.Unknown -> Triple("未知", QQ3Colors.Neutral, QQ3Colors.InkSecondary)
}

/**
 * 三态转换：null → 未知。
 */
private fun triState(
    value: Boolean?,
    trueText: String,
    falseText: String,
): Triple<String, Color, Color> = when (value) {
    true -> Triple(trueText, QQ3Colors.Success, QQ3Colors.Success)
    false -> Triple(falseText, QQ3Colors.Warning, QQ3Colors.Warning)
    null -> Triple("未知", QQ3Colors.Neutral, QQ3Colors.InkSecondary)
}

/**
 * 车身状态只读行：未知值显示「—」，不猜。
 *
 * 原位于安全页；安全页移除后迁到这里，供「我的」页的车身状态卡使用。
 */
@Composable
fun BodyStatusRows(snapshot: VehicleSnapshot) {
    fun boolText(value: Boolean?, trueText: String, falseText: String): String? = when (value) {
        true -> trueText
        false -> falseText
        null -> null
    }
    val windowText = when (snapshot.windowMode) {
        WindowMode.Closed -> "已关闭"
        WindowMode.Vent -> "留缝"
        WindowMode.Open -> "已开启"
        WindowMode.Transition -> "切换中"
        WindowMode.Unknown -> null
    }
    KeyValueRow(
        "车锁",
        when (snapshot.doorLocked) {
            true -> "已上锁"
            false -> "未上锁"
            null -> null
        },
        valueColor = when (snapshot.doorLocked) {
            true -> QQ3Colors.Success
            false -> QQ3Colors.Warning
            null -> QQ3Colors.InkSecondary
        },
    )
    KeyValueRow("车门", boolText(snapshot.doorsClosed, "已关闭", "未关闭"))
    KeyValueRow("车窗", windowText)
    KeyValueRow("前备箱", boolText(snapshot.hoodClosed, "已关闭", "已开启"))
    KeyValueRow("空调", boolText(snapshot.airOn, "已开启", "已关闭"))
    KeyValueRow("充电枪", boolText(snapshot.chargeGunPlugged, "已插入", "未插入"))
    KeyValueRow("驻车", boolText(snapshot.parking, "驻车中", "行驶中"))
    KeyValueRow(
        "在线",
        boolText(snapshot.online, "在线", "离线"),
        valueColor = when (snapshot.online) {
            true -> QQ3Colors.Success
            false -> QQ3Colors.InkSecondary
            null -> QQ3Colors.InkSecondary
        },
    )
}
