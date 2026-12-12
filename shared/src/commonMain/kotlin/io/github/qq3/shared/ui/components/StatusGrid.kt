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
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 车辆状态网格。
 *
 * 每个格子表达「图标 + 状态点 + 标签」。
 * 状态点三态：正常(绿) / 需注意(橙) / 未知(灰)——
 * 未知绝不显示成"正常"，这是本项目一贯的原则。
 *
 * [title] 由本组件自己画在卡内顶部，而不是让调用方在外面包一层 [SectionCard]：
 * 本组件已自带玻璃卡片，外面再包会变成卡套卡。传 null 则只画网格。
 */
@Composable
fun StatusGrid(
    snapshot: VehicleSnapshot,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val items = switchItems(snapshot) +
        listOf(StatusItem(IconKind.Tyre, "胎压", tyreState(snapshot.tyreWarning)))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            .padding(QQ3Spacing.md),
    ) {
        title?.let {
            Text(
                text = it,
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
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
    }
}

/**
 * 开关状态的五个车身条目：车门 / 车窗 / 空调 / 前备箱 / 充电枪。
 *
 * 状态页的 [StatusGrid] 与首页的 [SwitchStateRow] 共用这一份，文案与配色只在
 * 这里定义一次。胎压不在此列：状态页由 [StatusGrid] 自己追加（带图标），
 * 首页紧邻的四轮胎压行比汇总格更细，不重复。
 */
private fun switchItems(snapshot: VehicleSnapshot): List<StatusItem> = listOf(
    StatusItem(IconKind.Car, "车门", triState(
        snapshot.doorsClosed, trueText = "已关", falseText = "未关"
    )),
    StatusItem(IconKind.Window, "车窗", windowState(snapshot.windowMode)),
    StatusItem(IconKind.Snowflake, "空调", triState(
        snapshot.airOn, trueText = "开启", falseText = "关闭"
    )),
    StatusItem(IconKind.Hood, "前备箱", triState(
        snapshot.hoodClosed, trueText = "关闭", falseText = "开启"
    )),
    StatusItem(IconKind.Plug, "充电枪", triState(
        snapshot.chargeGunPlugged, trueText = "已插", falseText = "未插"
    )),
)

/**
 * 开关状态行（首页用的紧凑版）：一行五格，「● 标签 / 状态」。
 *
 * 与 [StatusGrid] 表达同一批状态，差别只在排布：状态页有整页空间，每格
 * 带 20dp 图标、独立成卡；首页一屏要放下车图、读数、胎压和地图，
 * 所以这里不带图标、不自带卡片，由调用方放进现有卡片的一行里。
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
            .background(QQ3Colors.SurfaceMuted)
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
            // 状态值用 [QQ3Type.Label]，格子标签用 [QQ3Type.Micro]：
            // 两者曾是 10sp / 9sp，压到同一档就只剩颜色差异，主次消失。
            Text(item.stateText, fontSize = QQ3Type.Label, color = QQ3Colors.Ink)
        }
        Text(item.label, fontSize = QQ3Type.Micro, color = QQ3Colors.InkSecondary)
    }
}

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
