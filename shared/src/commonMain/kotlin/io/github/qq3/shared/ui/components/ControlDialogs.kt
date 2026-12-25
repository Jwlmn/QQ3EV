package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 车窗三档选择弹窗：关窗 / 留缝 / 开窗。
 *
 * 只负责选档位；选完由调用方交给 App 层的统一二次确认。当前档位用浅蓝底
 * 与「当前」标出，避免用户重复点同一档。
 */
@Composable
fun WindowPickerDialog(
    windowMode: WindowMode,
    busy: Boolean,
    onPick: (ControlAction) -> Unit,
    onDismiss: () -> Unit,
) {
    QQ3Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Text(
            "车窗",
            fontSize = QQ3Type.BarTitle,
            fontWeight = FontWeight.Bold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.xs)) {
            PickerChoice(
                icon = IconKind.Window,
                label = "关窗",
                current = windowMode == WindowMode.Closed,
                enabled = !busy,
                onClick = { onPick(ControlAction.WINDOW_CLOSE) },
            )
            PickerChoice(
                icon = IconKind.Vent,
                label = "留缝",
                current = windowMode == WindowMode.Vent,
                enabled = !busy,
                onClick = { onPick(ControlAction.WINDOW_VENT) },
            )
            PickerChoice(
                icon = IconKind.WindowOpen,
                label = "开窗",
                current = windowMode == WindowMode.Open,
                enabled = !busy,
                onClick = { onPick(ControlAction.WINDOW_OPEN) },
            )
        }
        Spacer(Modifier.height(QQ3Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        }
    }
}

/**
 * 前 / 后备箱选择弹窗：一个入口里先选舱门，再选开启或关闭。
 *
 * 后备箱在车况里没有开闭状态字段，因此不标「当前」；前备箱按 [hoodClosed]
 * 标出当前档。这里只负责选动作，二次确认仍由 App 层统一弹窗。
 * 两项控制均未在 QQ3 实车验证，失败以服务端回执为准。
 */
@Composable
fun TrunkPickerDialog(
    hoodClosed: Boolean?,
    busy: Boolean,
    onPick: (ControlAction) -> Unit,
    onDismiss: () -> Unit,
) {
    QQ3Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Text(
            "前 / 后备箱",
            fontSize = QQ3Type.BarTitle,
            fontWeight = FontWeight.Bold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.xs))
        Text(
            "控制能力尚未实机验证，失败以服务端回执为准。",
            fontSize = QQ3Type.Meta,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.height(QQ3Spacing.md))
        Text(
            "后备箱",
            fontSize = QQ3Type.Label,
            fontWeight = FontWeight.SemiBold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.xs))
        Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.xs)) {
            PickerChoice(
                icon = IconKind.Trunk,
                label = "开启后备箱",
                current = false,
                enabled = !busy,
                onClick = { onPick(ControlAction.TRUNK_OPEN) },
            )
            PickerChoice(
                icon = IconKind.Trunk,
                label = "关闭后备箱",
                current = false,
                enabled = !busy,
                onClick = { onPick(ControlAction.TRUNK_CLOSE) },
            )
        }
        Spacer(Modifier.height(QQ3Spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "前备箱",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                when (hoodClosed) {
                    true -> "当前已关闭"
                    false -> "当前已开启"
                    null -> "状态未知"
                },
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
            )
        }
        Spacer(Modifier.height(QQ3Spacing.xs))
        Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.xs)) {
            PickerChoice(
                icon = IconKind.Hood,
                label = "开启前备箱",
                current = hoodClosed == false,
                enabled = !busy,
                onClick = { onPick(ControlAction.FRUNK_OPEN) },
            )
            PickerChoice(
                icon = IconKind.Hood,
                label = "关闭前备箱",
                current = hoodClosed == true,
                enabled = !busy,
                onClick = { onPick(ControlAction.FRUNK_CLOSE) },
            )
        }
        Spacer(Modifier.height(QQ3Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        }
    }
}

@Composable
private fun PickerChoice(
    icon: IconKind,
    label: String,
    current: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(if (current) QQ3Colors.AccentSoft else QQ3Colors.SurfaceMuted)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = QQ3Spacing.sm, vertical = QQ3Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QQ3Icon(icon, if (current) QQ3Colors.AccentStrong else QQ3Colors.Ink, size = 22.dp)
        Spacer(Modifier.width(QQ3Spacing.sm))
        Text(
            label,
            fontSize = QQ3Type.Label,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
            color = if (current) QQ3Colors.AccentStrong else QQ3Colors.Ink,
            modifier = Modifier.weight(1f),
        )
        if (current) {
            Text("当前", fontSize = QQ3Type.Meta, color = QQ3Colors.AccentStrong)
        }
    }
}

/**
 * 车锁/车窗动作的统一二次确认弹窗。
 *
 * 文案与旧 ControlSection 保持一致：说明这是会改变车身物理状态的实车动作，
 * 不恐吓，但要求确认。寻车需要控制密码，不走这个弹窗。
 */
@Composable
fun ControlConfirmDialog(
    action: ControlAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    QQ3Dialog(
        onDismissRequest = onDismiss,
    ) {
        Text(
            "确认${action.label}？",
            fontSize = QQ3Type.BarTitle,
            fontWeight = FontWeight.Bold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        Text(
            "指令将直接下发到车辆，执行后车身状态会改变。" +
                "请确认车辆周围无人、无遮挡，且你要操作的就是这辆车。",
            fontSize = QQ3Type.Label,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            TextButton(onClick = onConfirm) { Text("确认") }
        }
    }
}
