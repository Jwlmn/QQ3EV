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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.EntryRow
import io.github.qq3.shared.ui.components.HeroCard
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 爱车（首页）：只做概览与入口。
 *
 * 设计原则：首页不承载任何控制按钮。
 * 所有操作都通过入口进入二级页，避免一屏塞满 17 个可交互元素。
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
    onOpenControl: () -> Unit,
    onOpenStatus: () -> Unit,
    onOpenScenes: () -> Unit,
    onOpenAbout: () -> Unit,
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

        // ---- Hero：车图 + 电量/续航/车锁 ----
        HeroCard(
            snapshot = snapshot,
            carImageBytes = carImageBytes,
            nowMillis = nowMillis,
            showOdometer = false,
        )

        // ---- 功能入口 ----
        EntryRow(
            icon = IconKind.Lock,
            title = "远程控制",
            summary = controlSummary(snapshot),
            onClick = onOpenControl,
        )
        EntryRow(
            icon = IconKind.Gauge,
            title = "车辆状态",
            summary = statusSummary(snapshot),
            onClick = onOpenStatus,
        )
        EntryRow(
            icon = IconKind.Fire,
            title = "快捷场景",
            summary = "冬季暖车 · 夏季降温 · 离车上锁 · 通风换气",
            onClick = onOpenScenes,
            accent = QQ3Colors.Warning,
        )
        EntryRow(
            icon = IconKind.Info,
            title = "关于",
            summary = "非官方客户端 · 协议与安全说明",
            onClick = onOpenAbout,
            accent = QQ3Colors.InkSecondary,
        )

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

        Spacer(Modifier.height(QQ3Spacing.md))
    }
}

/** 控制入口的一行摘要：只讲当前状态，不列动作。 */
private fun controlSummary(s: VehicleSnapshot): String {
    val parts = buildList {
        add(
            when (s.doorLocked) {
                true -> "已锁车"
                false -> "未锁车"
                null -> "车锁未知"
            }
        )
        when (s.airOn) {
            true -> add("空调开")
            false -> add("空调关")
            null -> Unit
        }
        when (s.windowsClosed) {
            true -> add("车窗全关")
            false -> add("车窗未全关")
            null -> Unit
        }
    }
    return parts.joinToString(" · ")
}

/** 状态入口摘要：优先暴露异常项。 */
private fun statusSummary(s: VehicleSnapshot): String {
    val issues = buildList {
        if (s.tyreWarning == true) add("胎压告警")
        if (s.doorsClosed == false) add("车门未关")
        if (s.windowsClosed == false) add("车窗未关")
        if (s.hoodClosed == false) add("前备箱开")
    }
    if (issues.isNotEmpty()) return issues.joinToString(" · ")
    val battery = s.batteryPercent?.let { "电量 $it%" } ?: "电量未知"
    return "$battery · 无异常"
}
