package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.RecentCommand
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.components.GlassIconButton
import io.github.qq3.shared.ui.components.HeroGradient
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.KeyValueRow
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.RecentCommandsCard
import io.github.qq3.shared.ui.components.SurfaceCard
import io.github.qq3.shared.ui.components.TyreAlarmRow
import io.github.qq3.shared.ui.components.VehicleLocationCard
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 安全页：当前位置紧凑卡 + 车身状态 + 胎压 + 近期指令。
 *
 * 参考图的「哨兵」页包含哨兵模式、鹰眼、防盗提醒；QQ3 没有这些协议能力，
 * 因此这里只放 QQ3 实车验证过的内容：当前位置入口（点击进入地图二级页）、
 * 车身状态、四轮告警，以及本地保存的近期指令。
 */
@Composable
fun SafetyPage(
    snapshot: VehicleSnapshot,
    refreshing: Boolean,
    recentCommands: List<RecentCommand>,
    nowMillis: Long,
    address: String?,
    addressLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenHealth: () -> Unit,
    onClearHistory: () -> Unit,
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
                                "安全",
                                fontSize = QQ3Type.PageTitle,
                                fontWeight = FontWeight.Bold,
                                color = QQ3Colors.Ink,
                            )
                            Text(
                                "车辆位置与车身状态",
                                fontSize = QQ3Type.Meta,
                                color = QQ3Colors.InkSecondary,
                            )
                        }
                        GlassIconButton(
                            icon = IconKind.Refresh,
                            contentDescription = "刷新车况",
                            onClick = onRefresh,
                            enabled = !refreshing,
                            tint = QQ3Colors.Accent,
                        )
                    }
                    Spacer(Modifier.height(QQ3Spacing.md))
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = QQ3Spacing.md),
                verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
            ) {
                // ---- 当前位置（紧凑卡，点击进入地图二级页）----
                VehicleLocationCard(
                    snapshot = snapshot,
                    address = address,
                    addressLoading = addressLoading,
                    onClick = onOpenLocation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                )

                // ---- 车身状态 ----
                SurfaceCard(
                    modifier = Modifier.clickable(
                        onClickLabel = "打开车辆健康",
                        onClick = onOpenHealth,
                    ),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "车身状态",
                            fontSize = QQ3Type.Label,
                            fontWeight = FontWeight.SemiBold,
                            color = QQ3Colors.Ink,
                        )
                        Spacer(Modifier.weight(1f))
                        Text("详情", fontSize = QQ3Type.Meta, color = QQ3Colors.Accent)
                        Spacer(Modifier.width(2.dp))
                        QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 16.dp)
                    }
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    BodyStatusRows(snapshot)
                }

                // ---- 胎压 ----
                SurfaceCard(
                    modifier = Modifier.clickable(
                        onClickLabel = "打开车辆健康",
                        onClick = onOpenHealth,
                    ),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "胎压监测",
                            fontSize = QQ3Type.Label,
                            fontWeight = FontWeight.SemiBold,
                            color = QQ3Colors.Ink,
                        )
                        Spacer(Modifier.weight(1f))
                        val warning = snapshot.tyreWarning
                        Text(
                            when (warning) {
                                true -> "告警"
                                false -> "正常"
                                null -> "未知"
                            },
                            fontSize = QQ3Type.Meta,
                            color = when (warning) {
                                true -> QQ3Colors.Danger
                                false -> QQ3Colors.Success
                                null -> QQ3Colors.InkSecondary
                            },
                        )
                        Spacer(Modifier.width(2.dp))
                        QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 16.dp)
                    }
                    Spacer(Modifier.height(QQ3Spacing.md))
                    TyreAlarmRow(snapshot.tyreAlarms)
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    Text(
                        "QQ3 仅提供四轮告警状态，不提供胎压数值",
                        fontSize = QQ3Type.Micro,
                        color = QQ3Colors.InkSecondary,
                    )
                }

                // ---- 近期指令 ----
                RecentCommandsCard(
                    commands = recentCommands,
                    nowMillis = nowMillis,
                    onClear = onClearHistory,
                )
            }
        }
    }
}

/** 车身状态只读行：未知值显示「—」，不猜。 */
@Composable
internal fun BodyStatusRows(snapshot: VehicleSnapshot) {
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
