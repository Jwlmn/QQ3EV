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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import io.github.qq3.shared.CommandRecordOutcome
import io.github.qq3.shared.CommandSource
import io.github.qq3.shared.RecentCommand
import io.github.qq3.shared.formatCommandTime
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 近期指令卡：本地保存的最近 [COMMAND_HISTORY_CARD_LIMIT] 条车控记录。
 *
 * 记录只含动作名、结果、时间与来源；不展示服务端原始错误文本，也不含 VIN、
 * 位置或密码。完整历史在二级页分页展示，点击整张卡片进入。
 */
@Composable
fun RecentCommandsCard(
    commands: List<RecentCommand>,
    /** 本地保存的指令总数（卡片只展示最近几条） */
    totalCount: Int,
    nowMillis: Long,
    onClear: () -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmClear by remember { mutableStateOf(false) }

    SurfaceCard(modifier = modifier, onClick = onOpenAll) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "近期指令",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
            )
            Spacer(Modifier.width(QQ3Spacing.sm))
            Text(
                "共 $totalCount 条",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
            )
            Spacer(Modifier.weight(1f))
            if (commands.isNotEmpty()) {
                Text(
                    "清除",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.Accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClickLabel = "清除近期指令") { confirmClear = true }
                        .padding(horizontal = QQ3Spacing.sm, vertical = QQ3Spacing.xs),
                )
            }
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        if (commands.isEmpty()) {
            Text(
                "暂无指令记录。车锁、车窗、空调、寻车与预约充电下发后会记录在这里。",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.xs)) {
                commands.forEach { command ->
                    RecentCommandRow(command = command, nowMillis = nowMillis)
                }
            }
            Spacer(Modifier.height(QQ3Spacing.xs))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = QQ3Spacing.xs),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "查看全部",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.Accent,
                )
                QQ3Icon(IconKind.ChevronRight, QQ3Colors.Accent, size = 14.dp)
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除近期指令？") },
            text = { Text("仅删除本机保存的指令记录，不影响账号与车辆。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
fun RecentCommandRow(
    command: RecentCommand,
    nowMillis: Long,
) {
    val (outcomeText, outcomeColor) = when (command.outcome) {
        CommandRecordOutcome.Success -> "成功" to QQ3Colors.Success
        CommandRecordOutcome.Pending -> "已受理" to QQ3Colors.Warning
        CommandRecordOutcome.Failed -> "失败" to QQ3Colors.Danger
        CommandRecordOutcome.Uncertain -> "结果未知" to QQ3Colors.Warning
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(QQ3Colors.SurfaceMuted),
            contentAlignment = Alignment.Center,
        ) {
            QQ3Icon(iconForCommand(command.label), QQ3Colors.InkSecondary, size = 17.dp)
        }
        Spacer(Modifier.width(QQ3Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                command.label,
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = QQ3Colors.Ink,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${command.source.label}下发",
                    fontSize = QQ3Type.Micro,
                    color = if (command.source == CommandSource.WEAR) {
                        QQ3Colors.Accent
                    } else {
                        QQ3Colors.InkSecondary
                    },
                )
                Text(
                    " · ${formatCommandTime(command.timestampMillis, nowMillis)}",
                    fontSize = QQ3Type.Micro,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }
        Text(
            outcomeText,
            fontSize = QQ3Type.Meta,
            color = outcomeColor,
        )
    }
}

/** 仅用于记录的图标展示，不参与任何逻辑判断。 */
private fun iconForCommand(label: String): IconKind = when {
    label.contains("窗") -> IconKind.Window
    label.contains("寻车") || label.contains("鸣笛") -> IconKind.Horn
    label.contains("空调") -> IconKind.Snowflake
    label.contains("预约") || label.contains("充电") -> IconKind.Plug
    label.contains("锁") -> IconKind.Lock
    else -> IconKind.Clock
}
