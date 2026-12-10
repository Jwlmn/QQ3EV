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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.TripStoreStats
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.BottomNavHeight
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 我的：账号与车辆信息、本地缓存管理、退出登录。 */
@Composable
fun ProfilePage(
    vehicle: Vehicle?,
    snapshot: VehicleSnapshot?,
    /** 行程本地缓存统计；null 表示未启用本地库 */
    cacheStats: TripStoreStats?,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.md))

        Text("我的", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)

        SectionTitle("当前车辆")
        InfoCard {
            InfoRow("名称", vehicle?.name)
            InfoRow("车型", vehicle?.model)
            InfoRow("VIN", vehicle?.maskedVin)
            InfoRow(
                "在线状态",
                when (snapshot?.online) {
                    true -> "在线"
                    false -> "离线"
                    null -> null
                },
            )
        }

        SectionTitle("本地缓存")
        InfoCard {
            InfoRow("行程记录", cacheStats?.let { "${it.tripCount} 条" })
            InfoRow("地点缓存", cacheStats?.let { "${it.placeCount} 个" })
            InfoRow(
                "时间范围",
                cacheStats?.let { stats ->
                    val from = stats.earliestDay
                    val to = stats.latestDay
                    if (from != null && to != null) "$from ~ $to" else "暂无数据"
                },
            )
        }
        ActionCard(
            icon = IconKind.Refresh,
            title = "清除缓存",
            subtitle = "删除本机保存的行程与地点记录，不影响账号",
            onClick = { confirmClearCache = true },
            danger = true,
        )

        SectionTitle("账号")
        ActionCard(
            icon = IconKind.User,
            title = "退出登录",
            subtitle = "清除本地会话，需重新验证",
            onClick = { confirmLogout = true },
            danger = true,
        )

        // 尾部留白 = 导航栏高度 + 常规间距：让最后一屏内容能滚到玻璃导航栏下方，
        // 而不是被它盖住（内容区本身没有加底部内边距，见 App.kt）。
        Spacer(Modifier.height(BottomNavHeight + QQ3Spacing.md))
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text("清除本地缓存？") },
            text = {
                Text(
                    "将删除本机保存的全部行程轨迹与地点记录。" +
                        "厂商只保留最近 7 天，清除后更早的历史将无法找回。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearCache = false
                    onClearCache()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) { Text("取消") }
            },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("确认退出登录？") },
            text = { Text("本地会话将被清除，下次需要重新走短信验证码登录。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text("退出") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            .padding(QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) { content() }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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

@Composable
private fun ActionCard(
    icon: IconKind,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            .clickable(onClick = onClick)
            .padding(QQ3Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QQ3Icon(
            icon,
            if (danger) QQ3Colors.Danger else QQ3Colors.Accent,
            size = 20.dp,
        )
        Spacer(Modifier.size(QQ3Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (danger) QQ3Colors.Danger else QQ3Colors.Ink,
            )
            Text(subtitle, fontSize = 11.sp, color = QQ3Colors.InkSecondary)
        }
        QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 18.dp)
    }
}
