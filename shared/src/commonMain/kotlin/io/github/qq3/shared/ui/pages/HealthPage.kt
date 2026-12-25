package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.GlassIconButton
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.KeyValueRow
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.StatusPill
import io.github.qq3.shared.ui.components.TyreAlarmRow
import io.github.qq3.shared.ui.components.formatCurrent
import io.github.qq3.shared.ui.components.formatPower
import io.github.qq3.shared.ui.components.formatVoltage
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 车辆健康二级页：四轮胎压告警、动力电池读数、车身状态。
 *
 * 只展示 QQ3 实车验证过的字段：
 * - 胎压只有四轮告警标志，没有压力/温度数值；
 * - 电池电压/电流/功率是电池端读数，高压休眠时为「—」；
 * - `fastChargingState` 等未验证或不可靠字段不在界面使用。
 */
@Composable
fun HealthPage(
    snapshot: VehicleSnapshot,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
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
                .padding(horizontal = QQ3Spacing.md)
                .padding(bottom = QQ3Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
            PageTopBar(
                title = "车辆健康",
                subtitle = "胎压告警与电池读数",
                onBack = onBack,
                showBack = false,
                trailing = {
                    GlassIconButton(
                        icon = IconKind.Refresh,
                        contentDescription = "刷新车辆健康",
                        onClick = onRefresh,
                        enabled = !refreshing,
                        tint = QQ3Colors.Accent,
                    )
                },
            )

            // ---- 胎压 ----
            SectionCard(
                title = "胎压监测",
                trailing = {
                    val warning = snapshot.tyreWarning
                    StatusPill(
                        text = when (warning) {
                            true -> "告警"
                            false -> "正常"
                            null -> "未知"
                        },
                        color = when (warning) {
                            true -> QQ3Colors.Danger
                            false -> QQ3Colors.Success
                            null -> QQ3Colors.InkSecondary
                        },
                    )
                },
            ) {
                TyreAlarmRow(tyreAlarms = snapshot.tyreAlarms)
                Spacer(Modifier.height(QQ3Spacing.sm))
                Text(
                    "QQ3 仅提供四轮告警状态，不提供胎压数值或胎温",
                    fontSize = QQ3Type.Micro,
                    color = QQ3Colors.InkSecondary,
                )
            }

            // ---- 动力电池 ----
            SectionCard(title = "动力电池") {
                KeyValueRow(
                    "电量",
                    snapshot.batteryPercent?.let { "$it%" },
                )
                KeyValueRow(
                    "续航",
                    snapshot.rangeKm?.let { "$it km" },
                )
                KeyValueRow(
                    "CLTC 续航",
                    snapshot.rangeCltcKm?.let { "$it km" },
                )
                KeyValueRow(
                    "电池温度",
                    snapshot.batteryTemperature?.let { "$it ℃" },
                )
                KeyValueRow(
                    "电池电压",
                    snapshot.batteryVoltage?.let { formatVoltage(it) },
                )
                KeyValueRow(
                    "电池电流",
                    snapshot.batteryCurrent?.let { formatCurrent(it) },
                )
                KeyValueRow(
                    "电池功率",
                    snapshot.batteryPowerKw?.let { formatPower(it) },
                )
                KeyValueRow(
                    "充电枪",
                    when (snapshot.chargeGunPlugged) {
                        true -> "已插入"
                        false -> "未插入"
                        null -> null
                    },
                )
            }

            // ---- 车身状态 ----
            SectionCard(title = "车身状态") {
                BodyStatusRows(snapshot)
                KeyValueRow(
                    "累计里程",
                    snapshot.odometerKm?.let { "${it.toInt()} km" },
                )
                KeyValueRow(
                    "数据时间",
                    snapshot.lastSeenAbsolute(),
                )
            }
        }
    }
}
