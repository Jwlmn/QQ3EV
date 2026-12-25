package io.github.qq3.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 车窗三档选项；列表提到顶层，避免每次重组重启滚轮自动选择 Effect。 */
private val WINDOW_PICKER_OPTIONS = listOf(
    "关窗" to ControlAction.WINDOW_CLOSE,
    "留缝" to ControlAction.WINDOW_VENT,
    "开窗" to ControlAction.WINDOW_OPEN,
)

/** 前/后备箱四个动作选项；列表提到顶层，理由同上。 */
private val TRUNK_PICKER_OPTIONS = listOf(
    "开启后备箱" to ControlAction.TRUNK_OPEN,
    "关闭后备箱" to ControlAction.TRUNK_CLOSE,
    "开启前备箱" to ControlAction.FRUNK_OPEN,
    "关闭前备箱" to ControlAction.FRUNK_CLOSE,
)

/**
 * 车窗三档选择弹窗：关窗 / 留缝 / 开窗，滚轮滚动选择。
 *
 * 只负责选档位；选完点「确定」后由调用方交给 App 层的统一二次确认。
 * 滚轮初始停在车端当前档位，滚动过程只改选中项，不会直接下发指令。
 */
@Composable
fun WindowPickerDialog(
    windowMode: WindowMode,
    busy: Boolean,
    onPick: (ControlAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember {
        mutableStateOf(
            when (windowMode) {
                WindowMode.Vent -> 1
                WindowMode.Open -> 2
                else -> 0
            }
        )
    }

    QQ3Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Text(
            "车窗",
            fontSize = QQ3Type.BarTitle,
            fontWeight = FontWeight.Bold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.xs))
        Text(
            "当前：${windowModeText(windowMode)}",
            fontSize = QQ3Type.Meta,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        WheelColumn(
            items = WINDOW_PICKER_OPTIONS,
            selectedIndex = picked,
            onSelectIndex = { picked = it },
            label = { it.first },
            enabled = !busy,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
            TextButton(
                onClick = { onPick(WINDOW_PICKER_OPTIONS[picked].second) },
                enabled = !busy,
            ) { Text("确定") }
        }
    }
}

/**
 * 前 / 后备箱选择弹窗：一个入口里用滚轮选舱门与开启或关闭。
 *
 * 后备箱在车况里没有开闭状态字段，因此只展示前备箱状态（按 [hoodClosed]）。
 * 这里只负责选动作，点「确定」后二次确认仍由 App 层统一弹窗。
 * 两项控制均未在 QQ3 实车验证，失败以服务端回执为准。
 */
@Composable
fun TrunkPickerDialog(
    hoodClosed: Boolean?,
    busy: Boolean,
    onPick: (ControlAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember { mutableStateOf(0) }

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
        Spacer(Modifier.height(QQ3Spacing.xs))
        Text(
            "前备箱：${when (hoodClosed) {
                true -> "当前已关闭"
                false -> "当前已开启"
                null -> "状态未知"
            }}",
            fontSize = QQ3Type.Meta,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        WheelColumn(
            items = TRUNK_PICKER_OPTIONS,
            selectedIndex = picked,
            onSelectIndex = { picked = it },
            label = { it.first },
            enabled = !busy,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
            TextButton(
                onClick = { onPick(TRUNK_PICKER_OPTIONS[picked].second) },
                enabled = !busy,
            ) { Text("确定") }
        }
    }
}

private fun windowModeText(mode: WindowMode): String = when (mode) {
    WindowMode.Closed -> "已关闭"
    WindowMode.Vent -> "留缝中"
    WindowMode.Open -> "已打开"
    WindowMode.Transition -> "切换中"
    WindowMode.Unknown -> "状态未知"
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
