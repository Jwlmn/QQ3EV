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
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 我的：账号与车辆信息、关于、退出登录。 */
@Composable
fun ProfilePage(
    vehicle: Vehicle?,
    snapshot: VehicleSnapshot?,
    onLogout: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    var confirmLogout by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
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

        SectionTitle("其他")
        ActionCard(
            icon = IconKind.Info,
            title = "关于",
            subtitle = "协议说明与安全边界",
            onClick = onOpenAbout,
        )
        ActionCard(
            icon = IconKind.User,
            title = "退出登录",
            subtitle = "清除本地会话，需重新验证",
            onClick = { confirmLogout = true },
            danger = true,
        )

        Spacer(Modifier.height(QQ3Spacing.md))

        Text(
            "非官方客户端，与奇瑞汽车无隶属关系。\n仅用于本人拥有或已获授权的账号和车辆。",
            fontSize = 11.sp,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(QQ3Spacing.xl))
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
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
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
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .clickable(onClick = onClick)
            .padding(QQ3Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QQ3Icon(
            icon,
            if (danger) QQ3Colors.Danger else QQ3Colors.QQBlue,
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
