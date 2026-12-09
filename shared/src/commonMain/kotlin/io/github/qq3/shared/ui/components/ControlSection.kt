package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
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
 */
@Composable
fun ControlSection(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    enabled: Boolean,
    onAction: (ControlAction) -> Unit,
    /** 点击空调按钮时进入设置页（温度/时长可选） */
    onOpenAir: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<ControlAction?>(null) }

    fun trigger(action: ControlAction) {
        if (action.requiresConfirm) pending = action else onAction(action)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // ---- 主控 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            val locked = snapshot.doorLocked == true
            ControlButton(
                icon = if (locked) IconKind.Lock else IconKind.Unlock,
                label = if (locked) "已锁车" else "锁车",
                active = locked,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.LOCK) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                icon = IconKind.Unlock,
                label = "解锁",
                active = snapshot.doorLocked == false,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.UNLOCK) },
                modifier = Modifier.weight(1f),
                danger = true,
            )
            val airOn = snapshot.airOn == true
            ControlButton(
                // 空调开=雪花（制冷态），关=气流（可用态）。温度计留给电池温度展示。
                icon = if (airOn) IconKind.Snowflake else IconKind.Wind,
                label = if (airOn) "空调开" else "空调",
                active = airOn,
                enabled = enabled && !busy,
                // 进入设置页，由用户指定温度与时长
                onClick = onOpenAir,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(QQ3Spacing.md))

        // ---- 次控：车窗三态 ----
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            ControlButton(
                icon = IconKind.Window,
                label = "关车窗",
                active = snapshot.windowsClosed == true,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_CLOSE) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                icon = IconKind.Vent,
                label = "留缝",
                active = false,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_VENT) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                icon = IconKind.WindowOpen,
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

/**
 * 单个控制按钮：自绘图标 + 文字。
 *
 * [active] 表达"当前已处于该状态"（如空调已开），让用户不读文字也能判断。
 */
@Composable
fun ControlButton(
    icon: IconKind,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val bg = when {
        !enabled -> QQ3Colors.CreamSoft
        active -> QQ3Colors.QQBlueSoft
        else -> QQ3Colors.Card
    }
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
        active -> QQ3Colors.QQBlueDark
        danger -> QQ3Colors.Danger
        else -> QQ3Colors.Ink
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(bg)
            // 极淡的投影让卡片从奶油底上"浮"起来一点，不再是平面贴纸
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(QQ3Shapes.Button),
                ambientColor = QQ3Colors.Ink.copy(alpha = 0.06f),
                spotColor = QQ3Colors.Ink.copy(alpha = 0.08f),
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = QQ3Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QQ3Icon(icon, fg, size = 26.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/**
 * 区块标题：小型 overline 风格。
 *
 * 刻意比正文轻——区块的归属感由留白与卡片分组承担，
 * 标题只做安静的注脚，不与内容抢视觉。
 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        color = QQ3Colors.InkSecondary.copy(alpha = 0.85f),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, bottom = QQ3Spacing.xs),
    )
}
