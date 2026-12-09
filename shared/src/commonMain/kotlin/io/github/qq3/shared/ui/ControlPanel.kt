package io.github.qq3.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction

/**
 * 控制面板。
 *
 * 只暴露 QQ3 实车验证过的 7 个动作。高风险动作（解锁、全开车窗）
 * 点击后先弹二次确认——手环/误触场景尤其重要。
 *
 * 车辆离线时按钮仍可点，但会提示"车辆离线，可能无响应"，
 * 因为 online=0 未必等于真的不可控（可能是车机休眠）。
 */
@Composable
fun ControlPanel(
    enabled: Boolean,
    busy: Boolean,
    online: Boolean?,
    onAction: (ControlAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<ControlAction?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("远程控制", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (busy) {
                    Text("执行中…", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }

            if (online == false) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "车辆离线，指令可能无响应",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(16.dp))

            // 两列网格
            val actions = ControlAction.entries
            actions.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { action ->
                        val isHighRisk = action.requiresConfirm
                        val onClick = {
                            if (isHighRisk) pending = action else onAction(action)
                        }
                        if (isHighRisk) {
                            OutlinedButton(
                                onClick = onClick,
                                enabled = enabled && !busy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) { Text(action.label, fontSize = 14.sp) }
                        } else {
                            Button(
                                onClick = onClick,
                                enabled = enabled && !busy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) { Text(action.label, fontSize = 14.sp) }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
            }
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
