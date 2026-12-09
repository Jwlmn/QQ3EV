package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.chargeDurationMinutes
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.TimeWheel
import io.github.qq3.shared.ui.components.WeekdaySelector
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 充电预约页。
 *
 * 语义说明（来自 SDK 文档）：
 * - 保存会**整条替换**服务端计划，不是增量修改。
 * - 结束时间早于开始时间时视为次日。
 * - 相同时间有全天/零时长歧义，因此本地直接拒绝。
 */
@Composable
fun ChargePage(
    current: ChargeSchedule?,
    busy: Boolean,
    message: String?,
    onBack: () -> Unit,
    onSave: (ChargeSchedule) -> Unit,
) {
    // 以服务端现有计划为初值；没有计划时用默认值
    var draft by remember(current) { mutableStateOf(current ?: ChargeSchedule.Default) }
    var confirmSave by remember { mutableStateOf(false) }

    val duration = chargeDurationMinutes(draft.startTime, draft.endTime)
    val sameTime = draft.startTime == draft.endTime
    val canSave = !busy && duration != null && draft.weekdays.isNotEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(
            title = "充电预约",
            subtitle = when {
                current == null -> "当前无预约计划"
                current.masterEnabled -> "预约已开启"
                else -> "预约已关闭"
            },
            onBack = onBack,
        )

        // ---- 总开关 ----
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("预约充电", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = QQ3Colors.Ink)
                Text(
                    if (draft.masterEnabled) "到点自动开始充电" else "预约已关闭，不会自动充电",
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
            Switch(
                checked = draft.masterEnabled,
                onCheckedChange = { draft = draft.copy(masterEnabled = it) },
                enabled = !busy,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                    checkedTrackColor = QQ3Colors.QQBlue,
                ),
            )
        }

        // ---- 时间 ----
        SectionTitle("充电时段")
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            TimeWheel(
                value = draft.startTime,
                onValueChange = { draft = draft.copy(startTime = it) },
                label = "开始",
                modifier = Modifier.weight(1f),
            )
            TimeWheel(
                value = draft.endTime,
                onValueChange = { draft = draft.copy(endTime = it) },
                label = "结束",
                modifier = Modifier.weight(1f),
            )
        }

        // 时长 / 跨天提示
        when {
            sameTime -> Text(
                "开始与结束时间相同，无法确定时长",
                fontSize = 12.sp,
                color = QQ3Colors.Danger,
                modifier = Modifier.fillMaxWidth(),
            )
            duration != null -> {
                val crossesMidnight = duration > 0 && draft.endTime < draft.startTime
                Text(
                    text = "共 ${duration / 60} 小时 ${duration % 60} 分" +
                        if (crossesMidnight) "（次日结束）" else "",
                    fontSize = 12.sp,
                    color = QQ3Colors.InkSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // ---- 重复日 ----
        SectionTitle("重复")
        WeekdaySelector(
            selected = draft.weekdays,
            onToggle = { day ->
                val next = draft.weekdays.toMutableSet()
                if (!next.add(day)) next.remove(day)
                draft = draft.copy(weekdays = next)
            },
        )
        if (draft.weekdays.isEmpty()) {
            Text(
                "至少选择一个重复日",
                fontSize = 12.sp,
                color = QQ3Colors.Danger,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // ---- 保存 ----
        Spacer(Modifier.height(QQ3Spacing.sm))
        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(QQ3Shapes.Button))
                .background(if (canSave) QQ3Colors.QQBlue else QQ3Colors.CreamSoft)
                .then(if (canSave) Modifier.clickable { confirmSave = true } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (busy) "保存中…" else "保存计划",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (canSave) androidx.compose.ui.graphics.Color.White else QQ3Colors.InkSecondary,
            )
        }

        message?.let {
            Text(it, fontSize = 12.sp, color = QQ3Colors.QQBlueDark, modifier = Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("保存预约计划？") },
            text = {
                Text(
                    "将替换服务端现有计划为：\n" +
                        "${draft.startTime} → ${draft.endTime}，共 ${duration ?: 0} 分钟\n" +
                        "重复：${draft.weekdays.sorted().joinToString(",")}\n" +
                        "总开关：${if (draft.masterEnabled) "开" else "关"}"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSave = false
                    onSave(draft)
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSave = false }) { Text("取消") }
            },
        )
    }
}
