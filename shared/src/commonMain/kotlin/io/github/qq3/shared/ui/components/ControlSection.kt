package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 控制区：主控（高频）+ 次控（低频）。
 *
 * 只包含 QQ3 实车验证过的 7 个动作。闪灯鸣笛、天窗、启动车辆
 * 等不可用功能一律不出现——避免造出大量禁用按钮。
 *
 * 按钮的 [active] 状态直接反映当前车况，用户不读文字也能判断。
 */
@Composable
fun ControlSection(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    enabled: Boolean,
    onAction: (ControlAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<ControlAction?>(null) }

    fun trigger(action: ControlAction) {
        if (action.requiresConfirm) pending = action else onAction(action)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // ---- 主控：锁车 / 解锁 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            ControlButton(
                emoji = if (snapshot.doorLocked == true) "🔒" else "🔓",
                label = if (snapshot.doorLocked == true) "已锁车" else "锁车",
                active = snapshot.doorLocked == true,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.LOCK) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                emoji = "🔓",
                label = "解锁",
                active = snapshot.doorLocked == false,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.UNLOCK) },
                modifier = Modifier.weight(1f),
                danger = true,
            )
            ControlButton(
                emoji = if (snapshot.airOn == true) "❄️" else "🌡️",
                label = if (snapshot.airOn == true) "空调开" else "开空调",
                active = snapshot.airOn == true,
                enabled = enabled && !busy,
                onClick = {
                    trigger(
                        if (snapshot.airOn == true) ControlAction.AIR_OFF
                        else ControlAction.AIR_ON
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 次控：车窗三态 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            ControlButton(
                emoji = "🪟",
                label = "关车窗",
                active = snapshot.windowsClosed == true,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_CLOSE) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                emoji = "💨",
                label = "留缝",
                active = false,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_VENT) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                emoji = "⬇️",
                label = "全开",
                active = false,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_OPEN) },
                modifier = Modifier.weight(1f),
                danger = true,
            )
        }

        if (busy) {
            Spacer(Modifier.height(QQ3Spacing.sm))
            Text(
                "正在下发指令…",
                fontSize = 11.sp,
                color = QQ3Colors.QQBlue,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // 二次确认：解锁、全开车窗
    pending?.let { action ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("确认${action.label}？") },
            text = { Text("该操作会真实影响车辆状态，请确认周围环境安全。") },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    onAction(action)
                }) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
            },
        )
    }
}

/** 区块标题 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = QQ3Colors.InkSecondary,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = QQ3Spacing.sm),
    )
}
