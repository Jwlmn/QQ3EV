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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.AirDuration
import io.github.qq3.shared.AirTemperature
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.AirDurationPicker
import io.github.qq3.shared.ui.components.HeroGradient
import io.github.qq3.shared.ui.components.PrimaryActionButton
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.StatusPill
import io.github.qq3.shared.ui.components.SurfaceCard
import io.github.qq3.shared.ui.components.TemperatureStepper
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 空调页：专注「开关 + 目标温度 + 开启时长」。
 *
 * QQ3 车端不支持设置 AC 开关、制冷/制热模式或风量（2026-12-10 实车确认），
 * 因此这里不出现模式段选、座椅通风加热、除霜、换气等参考图里的功能。
 * 开启时长走协议的 `times` 字段：常开（不传）或 5–30 分钟。
 *
 * 所有控制语义仍由 App 层持有：
 * - 温度双向同步（车端上报 → 本地最后已知值）；
 * - 开着空调时调温 600ms 防抖后下发；
 * - 运行中改时长同样防抖后带当前温度重新下发（会重置倒计时）；
 * - 待确认意图值压住车端旧值，失败时回滚；
 * - 关闭空调走 AIR_OFF 白名单动作。
 */
@Composable
fun ClimatePage(
    snapshot: VehicleSnapshot,
    airOn: Boolean?,
    temperature: Int,
    temperatureRange: IntRange,
    durationMinutes: Int?,
    busy: Boolean,
    refreshing: Boolean,
    dataAgeMinutes: Long?,
    justCommandedOn: Boolean,
    pendingTemperature: Int?,
    onRefresh: () -> Unit,
    onTemperatureChange: (Int) -> Unit,
    onDurationChange: (Int?) -> Unit,
    onToggle: () -> Unit,
) {
    val on = airOn == true
    val pendingConfirm = justCommandedOn && !on
    val shownTemperature = AirTemperature.display(
        pending = pendingTemperature,
        lastKnown = temperature,
    )
    val statusText = when {
        on -> "运行中"
        pendingConfirm -> "已下发，待上报"
        else -> "已关闭"
    }
    val statusColor = when {
        on -> QQ3Colors.Success
        pendingConfirm -> QQ3Colors.Warning
        else -> QQ3Colors.InkSecondary
    }
    val stale = dataAgeMinutes != null && dataAgeMinutes >= 30

    QQ3PullRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = QQ3Spacing.lg),
        ) {
            HeroGradient {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = QQ3Spacing.md),
                ) {
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "空调",
                                fontSize = QQ3Type.PageTitle,
                                fontWeight = FontWeight.Bold,
                                color = QQ3Colors.Ink,
                            )
                            Text(
                                "座舱温度控制",
                                fontSize = QQ3Type.Meta,
                                color = QQ3Colors.InkSecondary,
                            )
                        }
                        StatusPill(text = statusText, color = statusColor)
                    }

                    // ---- 大号目标温度 ----
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = QQ3Spacing.lg, bottom = QQ3Spacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "目标温度",
                            fontSize = QQ3Type.Label,
                            color = QQ3Colors.InkSecondary,
                        )
                        Spacer(Modifier.height(QQ3Spacing.xs))
                        Row(verticalAlignment = Alignment.Bottom) {
                            val extreme = shownTemperature == AirTemperature.LO ||
                                shownTemperature == AirTemperature.HI
                            Text(
                                AirTemperature.label(shownTemperature),
                                fontSize = QQ3Type.Hero,
                                fontWeight = FontWeight.Bold,
                                color = if (on) QQ3Colors.Accent else QQ3Colors.Ink,
                            )
                            if (!extreme) {
                                Text(
                                    "℃",
                                    fontSize = QQ3Type.Value,
                                    color = if (on) QQ3Colors.Accent else QQ3Colors.Ink,
                                    modifier = Modifier.padding(bottom = 6.dp, start = 2.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(QQ3Spacing.xs))
                        Text(
                            when {
                                on -> "空调运行中 · 温度调整会自动下发"
                                pendingConfirm -> "已下发，等待车辆上报确认"
                                else -> "调整温度后点击开启"
                            },
                            fontSize = QQ3Type.Meta,
                            color = if (stale) QQ3Colors.Warning else QQ3Colors.InkSecondary,
                        )
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = QQ3Spacing.md),
                verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
            ) {
                SurfaceCard {
                    Text(
                        "空调控制",
                        fontSize = QQ3Type.Label,
                        fontWeight = FontWeight.SemiBold,
                        color = QQ3Colors.Ink,
                    )

                    Spacer(Modifier.height(QQ3Spacing.lg))
                    TemperatureStepper(
                        value = shownTemperature,
                        range = temperatureRange,
                        onValueChange = onTemperatureChange,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        compact = false,
                    )

                    Spacer(Modifier.height(QQ3Spacing.lg))
                    Text(
                        "运行时长",
                        fontSize = QQ3Type.Label,
                        fontWeight = FontWeight.SemiBold,
                        color = QQ3Colors.Ink,
                    )
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    AirDurationPicker(
                        selected = durationMinutes,
                        onSelect = onDurationChange,
                        enabled = !busy,
                    )
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    Text(
                        if (on) {
                            "修改时长会立即重新下发并重置倒计时"
                        } else {
                            "到达时长后空调自动关闭；常开由你手动关闭"
                        },
                        fontSize = QQ3Type.Micro,
                        color = QQ3Colors.InkSecondary,
                    )
                    Spacer(Modifier.height(QQ3Spacing.lg))

                    PrimaryActionButton(
                        text = when {
                            on -> "关闭空调"
                            else -> {
                                val tempText = AirTemperature.label(shownTemperature) +
                                    if (shownTemperature == AirTemperature.LO ||
                                        shownTemperature == AirTemperature.HI
                                    ) "" else "℃"
                                "开启空调 · $tempText · ${AirDuration.label(durationMinutes)}"
                            }
                        },
                        onClick = onToggle,
                        enabled = !busy,
                        containerColor = if (on) QQ3Colors.Ink else QQ3Colors.Accent,
                    )

                    if (pendingConfirm) {
                        Spacer(Modifier.height(QQ3Spacing.sm))
                        Text(
                            "已受理，等待车辆上报；结果未知时请勿重复操作",
                            fontSize = QQ3Type.Micro,
                            color = QQ3Colors.Warning,
                        )
                    }
                    if (stale) {
                        Spacer(Modifier.height(QQ3Spacing.sm))
                        Text(
                            "状态来自 ${dataAgeMinutes} 分钟前",
                            fontSize = QQ3Type.Micro,
                            color = QQ3Colors.Warning,
                        )
                    }
                }

                // ---- 能力说明 ----
                SurfaceCard(glass = false) {
                    Text(
                        "说明",
                        fontSize = QQ3Type.Label,
                        fontWeight = FontWeight.SemiBold,
                        color = QQ3Colors.Ink,
                    )
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    Text(
                        "QQ3 支持空调开关、15–31℃ 温度设定（LO / HI）与开启时长" +
                            "（常开或 5–30 分钟，对应协议的 times 字段）。" +
                            "车端未提供制冷制热模式、风量或座椅通风加热，因此界面不提供这些设置。" +
                            "开启时长按旧版协议实现，是否到点自动关闭以实车表现为准。",
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                    )
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    Text(
                        "车辆上电/启动状态下空调指令可能被车辆本体拒绝；失败原因会在顶部提示中显示。",
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                    )
                }
            }
        }
    }
}
