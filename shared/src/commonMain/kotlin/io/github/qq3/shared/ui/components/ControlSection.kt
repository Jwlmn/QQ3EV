package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 车门与车窗控制区：**一张卡**内两行，左侧小标签标明作用对象。
 *
 * 为什么把两组收进同一张卡（而不是各自一行平铺）：
 * 控制页要求一屏内看全「车锁 / 车窗 / 空调 / 电量」，原来两组各自带一个
 * 区块标题 + 大内边距，仅这两组就吃掉 240dp，电量管理被挤到导航栏后面。
 * 收进一张卡后省下约 60dp，同时「同属车身控制」这件事由卡片边界表达，
 * 比两个标题更省地方也更强。
 *
 * 分组依据仍是**作用对象**而非操作频率：车锁 2 个动作作用于全车门锁，
 * 车窗 3 个动作作用于四门车窗，靠左侧标签区分，不混在一排。
 *
 * 只包含 QQ3 实车验证过的动作。闪灯鸣笛、天窗、启动车辆等不可用功能
 * 一律不出现——避免造出大量禁用按钮。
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

    SurfaceCard(modifier = modifier) {
        // ---- 车锁 ----
        ControlGroup(label = "车锁") {
            val locked = snapshot.doorLocked == true
            ControlButton(
                icon = IconKind.Lock,
                label = "上锁",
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
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 车窗 ----
        ControlGroup(label = "车窗") {
            ControlButton(
                icon = IconKind.Window,
                label = "关窗",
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
                label = "开窗",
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
                color = QQ3Colors.Accent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // 二次确认：解锁、开窗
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
 * 卡内一行控制：左侧固定宽度的标签 + 右侧平铺按钮。
 *
 * 标签宽度取 30dp（两个汉字 11sp ≈ 22dp，留 8dp 呼吸），固定宽度让上下两行
 * 的按钮左边缘对齐——否则「车锁」比「车窗」窄，两行按钮会错位。
 */
@Composable
private fun ControlGroup(
    label: String,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.width(30.dp),
        )
        Spacer(Modifier.width(QQ3Spacing.xs))
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            content = content,
        )
    }
}

/**
 * 单个控制按钮：自绘图标 + 文字。
 *
 * [active] 表达"当前已处于该状态"（如车窗已全关），让用户不读文字也能判断。
 *
 * 底色用 [QQ3Colors.SurfaceMuted] 而不是纯白：按钮现在嵌在白色卡片里，
 * 白底白卡只能靠描边分层，一眼看不出哪里可点；浅灰底让「可点区域」自己显形。
 * 只有选中态才加描边——未选中也描边会让卡内出现大量细线，反而更乱。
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
    val shape = RoundedCornerShape(QQ3Shapes.Button)
    val bg = when {
        active -> QQ3Colors.AccentSoft
        else -> QQ3Colors.SurfaceMuted
    }
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
        active -> QQ3Colors.AccentStrong
        danger -> QQ3Colors.Danger
        else -> QQ3Colors.Ink
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            // 选中态用主色描边：只靠浅蓝底在手机上分辨不出来（实测踩过）。
            .then(
                if (active) Modifier.hairlineBorder(shape, QQ3Colors.Accent) else Modifier
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            // 上下 10dp + 图标 24dp + 间隔 4dp + 文字 ≈ 61dp 高，
            // 仍远高于 48dp 的无障碍触摸下限，同时把两组按钮从 176dp 压到 122dp。
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QQ3Icon(icon, fg, size = 24.dp)
            Spacer(Modifier.height(4.dp))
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
