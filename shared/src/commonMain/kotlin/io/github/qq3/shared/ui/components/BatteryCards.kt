package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.chargeDurationMinutes
import io.github.qq3.shared.halfHourSlot
import io.github.qq3.shared.slotToTime
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 电量与充电预约：**一张卡**内的两个区块。
 *
 * ## 为什么合并
 *
 * 电量与预约原本是「电量管理」二级页上的两张相邻卡片，搬进控制页后仍各占一卡，
 * 结果是同一件事（这台车还能充多久 / 什么时候充）被卡片边界切成两段，还要多付
 * 一次卡间距与一组内边距。合并后：电量是「现在」，预约是「接下来」，
 * 读完电量视线自然下移一行就是预约，语义更连贯，也省下约 170dp。
 *
 * ## 为什么预约区收成一行摘要
 *
 * 两排 3 行滚轮（开始 / 结束）是整页最占高度的控件：连标签约 150dp。
 * 但对「看」来说它只提供两个数字。所以默认只显示一行
 * 「每天 00:00 → 08:00 · 共 8 小时」，点这行才展开滚轮去改。
 * 展开是**同一张卡内**的原地展开，不是弹窗也不是跳页——改完直接在这张卡里保存。
 *
 * 总开关常显：它是这个卡最常用的动作，不该藏在展开层里。开关改动同样进入草稿，
 * 一旦与车端不一致就出现「保存计划」按钮（见 [dirty]），不会出现「改了没处保存」。
 *
 * ## 电量字段口径
 *
 * 只展示 QQ3 实车验证过会上报的字段。充电功率与剩余充满时间目前**没有可信字段**
 * （`/asd/v1/rt/data` 未登记这两个键，`remainingCharge` 在实车样本里是 65535
 * 无效哨兵），解析层已把它们过滤成 null，这里「拿不到就不显示」，
 * 而不是显示一个假的 0。
 *
 * ## 预约区语义（来自 SDK 文档，勿凭直觉改）
 *
 * - 保存会**整条替换**服务端计划，不是增量修改。
 * - 结束时间早于开始时间时视为次日。
 * - 相同时间有全天/零时长歧义，因此本地直接拒绝。
 *
 * ⚠️ [draft] 由调用方持有：控制页切 Tab 会离开组合树，状态留在本层会丢。
 */
@Composable
fun BatteryChargeCard(
    snapshot: VehicleSnapshot,
    draft: ChargeSchedule?,
    busy: Boolean,
    /** 草稿与车端计划是否已不同；为 true 时出现「保存计划」。 */
    dirty: Boolean,
    onDraftChange: (ChargeSchedule) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = "电量与充电", modifier = modifier) {
        BatteryBlock(snapshot)

        // draft 为 null 表示服务端计划还没读到：渲染一份捏造的表单更危险——
        // 用户可能照着它保存，把车端设置覆盖掉。
        if (draft != null) {
            Divider()
            ChargeScheduleBlock(
                draft = draft,
                busy = busy,
                dirty = dirty,
                onDraftChange = onDraftChange,
                onSave = onSave,
            )
        }
    }
}

/**
 * 卡内分隔：1dp 发丝线 + 上下各 12dp。
 *
 * 用线而不是再加一张卡：合并成一张卡的收益正是去掉卡边界，
 * 这里只需要一个「同一张卡里换了话题」的轻提示。
 */
@Composable
private fun Divider() {
    Spacer(Modifier.height(QQ3Spacing.md))
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(QQ3Colors.Hairline),
    )
    Spacer(Modifier.height(QQ3Spacing.md))
}

/**
 * 充电预约区块：总开关 + 两个小时间框（小时用加减、分钟 00/30 二选一）。
 *
 * ## 为什么不再有重复日选择
 *
 * 预约一律按**每天**执行（协议周值固定 1..7）。这一取舍在上一版「电量管理」
 * 独立页时就定过：7 个星期按钮要占一整行 32dp，而实际使用中几乎没人只给
 * 周三预约，真正的诉求是「每天到点充」。去掉后省一行，也少一个「一天都没选」
 * 的非法状态（原来还要为此写红色告警）。
 *
 * 读回服务端旧计划时若只选了部分星期，同样按每天展示与保存：
 * 与其显示一个用户已经无法编辑的子集，不如明确归一为每天，
 * 用户点保存即完成迁移（归一动作在 ChargeSchedule.normalizedForEditing）。
 *
 * ## 为什么是「小时间框」而不是滚轮 / 表盘
 *
 * 三种都试过，前两种的问题是**手势成本**而不是外观：
 * - 自绘滚轮：三行连续区域里只有中间一行生效，纵向拖动又和页面滚动同向，
 *   在可滚动的控制页里尤其容易拖错。
 * - 表盘弹窗：精准，但要经过「开弹窗 → 看懂指针 → 切到分钟 → 关弹窗」四步，
 *   改个整点也要走完全局，反馈链路太长。
 *
 * 这里回到最朴素的加减：整点用「− / +」一次跳 1 小时（跨 0 点回绕），
 * 分钟只有 00 / 30 两档，做成二选一的小段选。72 个可能值被压成
 * 「小时 24 档 + 分钟 2 档」，每次点击都直接落在结果上——没有瞄准、
 * 没有弹层，也不占用卡片之外的任何空间。
 *
 * ## 语义提醒（来自 SDK 文档，勿凭直觉改）
 *
 * - 保存会**整条替换**服务端计划，不是增量修改。
 * - 结束时间早于开始时间时视为次日（这里保留，只做文字提示）。
 * - 相同时间有全天/零时长歧义，因此本地直接拒绝保存。
 *
 * ⚠️ 草稿由调用方持有（控制页切 Tab 会离开组合树，留在这里会丢）。
 */
@Composable
private fun ChargeScheduleBlock(
    draft: ChargeSchedule,
    busy: Boolean,
    dirty: Boolean,
    onDraftChange: (ChargeSchedule) -> Unit,
    onSave: () -> Unit,
) {
    var confirmSave by remember { mutableStateOf(false) }

    val duration = chargeDurationMinutes(draft.startTime, draft.endTime)
    val valid = duration != null

    // ---- 标题 + 总开关 ----
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "预约充电",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = QQ3Colors.Ink,
            )
            Text(
                if (draft.masterEnabled) "每天到点自动开始充电" else "已关闭，不会自动充电",
                fontSize = 11.sp,
                color = if (draft.masterEnabled) QQ3Colors.InkSecondary else QQ3Colors.Warning,
            )
        }
        Switch(
            checked = draft.masterEnabled,
            onCheckedChange = { onDraftChange(draft.copy(masterEnabled = it)) },
            enabled = !busy,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = QQ3Colors.Accent,
            ),
        )
    }

    Spacer(Modifier.height(QQ3Spacing.md))

    // ---- 开始 / 结束 ----
    TimeRow(
        label = "开始",
        value = draft.startTime,
        enabled = !busy,
        onChange = { onDraftChange(draft.copy(startTime = it)) },
    )
    Spacer(Modifier.height(QQ3Spacing.sm))
    TimeRow(
        label = "结束",
        value = draft.endTime,
        enabled = !busy,
        onChange = { onDraftChange(draft.copy(endTime = it)) },
    )

    Spacer(Modifier.height(QQ3Spacing.sm))
    // 时长反馈：正常态是安静的灰字，异常态换告警色并说明原因，
    // 不等到点保存才拦——那时用户已经忘了自己改了什么。
    if (duration == null) {
        Text(
            "开始与结束时间相同，无法确定时长",
            fontSize = 12.sp,
            color = QQ3Colors.Danger,
        )
    } else {
        val crossesMidnight = draft.endTime < draft.startTime
        Text(
            "共 ${duration / 60} 小时 ${duration % 60} 分" +
                if (crossesMidnight) "（次日结束）" else "",
            fontSize = 12.sp,
            color = QQ3Colors.InkSecondary,
        )
    }

    // ---- 保存：只在「与车端不一致」时出现 ----
    //
    // 常驻一个大按钮会让「我只是来看看」也像有待办；不可用态用灰底，
    // 而不是静默禁用——否则用户会以为按钮坏了。
    if (dirty) {
        val canSave = !busy && valid
        Spacer(Modifier.height(QQ3Spacing.md))
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(QQ3Shapes.Button))
                .background(if (canSave) QQ3Colors.Accent else QQ3Colors.SurfaceMuted)
                .then(if (canSave) Modifier.clickable { confirmSave = true } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    busy -> "保存中…"
                    canSave -> "保存计划"
                    else -> "开始与结束时间相同，无法保存"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (canSave) Color.White else QQ3Colors.InkSecondary,
            )
        }
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("保存预约计划？") },
            text = {
                Text(
                    "将替换服务端现有计划为：\n" +
                        "每天 ${draft.startTime} → ${draft.endTime}，" +
                        "共 ${duration ?: 0} 分钟\n" +
                        "总开关：${if (draft.masterEnabled) "开" else "关"}"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSave = false
                    onSave()
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSave = false }) { Text("取消") }
            },
        )
    }
}

/**
 * 一行时间框：`开始   [−] 22:00 [+]`，每次点击整半小时。
 *
 * ## 为什么整体按半小时步进
 *
 * 第一版把「时」和「分」拆成两个控件（时用加减、分用 00/30 段选）。实际用起来
 * 是自相矛盾的：既然只有两个分钟档位，那「22:30 → 23:00」就要点一次分钟、
 * 再点一次小时；而用户心里的动作只是一个——「往后半小时」。
 *
 * 现在把时间当成**单一刻度值**：整个值就是一个半小时序号（0..47），
 * `−` / `+` 各动一格，跨小时、跨天自动进位。于是：
 * - 改「22:30 → 23:00」是一次点击，而不是两次
 * - 没有「先改时还是先改分」的选择负担
 * - 卡片上只有一组按钮，宽度也收得回一行
 *
 * 24 小时 × 2 档 = 48 个刻度，落在「−」上一点到底会回绕到 23:30，
 * 与钟表「倒退半小时」的直觉一致，也不会出现负值或 24:00 这种非法时间。
 *
 * ## 服务端非整点半点值怎么处理
 *
 * 实测服务端给过 `07:52` 这类值。显示时**就近吸附**（07:52 → 08:00），
 * 但不在进页面时静默改草稿：只有在用户真正点了 `−` / `+` 才按吸附后的刻度
 * 计算新值。这样「我什么都没点，时间却变了」不会发生，
 * 而一旦动手，得到的一定是干净的整点半点，可以安全回写车端。
 */
@Composable
private fun TimeRow(
    label: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    // 半小时序号：0 = 00:00，47 = 23:30
    val slot = halfHourSlot(value)

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 标签固定 30dp：两个汉字 11sp ≈ 22dp，与 ControlSection 的 ControlGroup
        // 一致，让「开始 / 结束」两行的框左边缘对齐。
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.width(30.dp),
        )
        Spacer(Modifier.width(QQ3Spacing.xs))

        Row(
            Modifier
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.SurfaceMuted)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniStepButton(
                symbol = "−",
                enabled = enabled,
                onClick = { onChange(slotToTime(slot - 1)) },
            )
            Text(
                slotToTime(slot),
                // maxLines=1：宽度意外不足时宁可横向溢出也不折行，
                // 折行会让「00:0 / 0」这种断字比溢出更糟。
                maxLines = 1,
                softWrap = false,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = QQ3Colors.Ink,
                // 固定宽度让「08:00」与「11:30」占同样宽，按钮不会左右跳。
                // 72dp 是实测下限：18sp + 五位字符约 62dp，留 10dp 呼吸；
                // 再窄就会折成两行（58dp 时「00:0」与「0」被拆开，踩过）。
                modifier = Modifier
                    .width(72.dp)
                    .padding(horizontal = QQ3Spacing.xs),
                textAlign = TextAlign.Center,
            )
            MiniStepButton(
                symbol = "+",
                enabled = enabled,
                onClick = { onChange(slotToTime(slot + 1)) },
            )
        }
    }
}

/** 小加减按钮：28dp 方块，够大能点、够小不抢视线。 */
@Composable
private fun MiniStepButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(if (enabled) QQ3Colors.Surface else Color.Transparent)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) QQ3Colors.Accent else QQ3Colors.InkSecondary.copy(alpha = 0.4f),
        )
    }
}

/**
 * 电量区块：大号电量 + 电量条 + 2×2 明细网格。
 */
@Composable
private fun BatteryBlock(snapshot: VehicleSnapshot) {
    val color = batteryColor(snapshot.batteryPercent)

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = snapshot.batteryPercent?.toString() ?: "—",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Text(
                text = if (snapshot.batteryPercent == null) "" else "%",
                fontSize = 14.sp,
                color = color,
                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            // 充电状态用胶囊标签：这是本卡最需要「一眼看到」的动态信息
            ChargingChip(snapshot.charging)
        }

        Spacer(Modifier.height(6.dp))
        BatteryBar(snapshot.batteryPercent, color)
        Spacer(Modifier.height(QQ3Spacing.sm))

        // 2×2 网格：两行就能放下四项，比四行竖排省一半高度
        Row(Modifier.fillMaxWidth()) {
            BatteryCell("综合续航", snapshot.rangeKm?.let { "$it km" }, Modifier.weight(1f))
            BatteryCell("CLTC 续航", snapshot.rangeCltcKm?.let { "$it km" }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(QQ3Spacing.xs))
        Row(Modifier.fillMaxWidth()) {
            BatteryCell("电池温度", snapshot.batteryTemperature?.let { "$it ℃" }, Modifier.weight(1f))
            BatteryCell(
                "充电枪",
                when (snapshot.chargeGunPlugged) {
                    true -> "已插入"
                    false -> "未插入"
                    null -> null
                },
                Modifier.weight(1f),
            )
        }

        // 充电功率与剩余时间：有有效值才显示这一行。
        //
        // 三个字段都已在解析层处理过「不该显示」的情形：
        // 功率要求 chargingFlag 为充电中（行驶中动能回收也会让 instRegenPower 为正），
        // 剩余时间在未插枪时是 65535 哨兵，因此这里「有值即显示」即可。
        if (snapshot.chargePowerKw != null || snapshot.chargeRemainMinutes != null ||
            snapshot.fastChargeRemainMinutes != null
        ) {
            Spacer(Modifier.height(QQ3Spacing.xs))
            Row(Modifier.fillMaxWidth()) {
                BatteryCell(
                    "充电功率",
                    snapshot.chargePowerKw?.let { formatPower(it) },
                    Modifier.weight(1f),
                )
                val remain = snapshot.fastChargeRemainMinutes ?: snapshot.chargeRemainMinutes
                BatteryCell("剩余充满", remain?.let { formatRemain(it) }, Modifier.weight(1f))
            }
        }
    }
}

/** 功率显示：小于 10kW 保留一位小数，其余取整——避免「7.0 kW」这种虚假精度。 */
internal fun formatPower(kw: Double): String =
    if (kw < 10) "${((kw * 10).toInt() / 10.0)} kW" else "${kw.toInt()} kW"

/** 剩余时间显示：分钟数 → 「X 小时 Y 分」，不足 1 小时只显示分钟。 */
internal fun formatRemain(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h <= 0 -> "$m 分"
        m == 0 -> "$h 小时"
        else -> "$h 小时 $m 分"
    }
}

/** 电量条：未知时留空底槽，不画任何填充。 */
@Composable
private fun BatteryBar(percent: Int?, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(QQ3Colors.SurfaceMuted),
    ) {
        if (percent != null) {
            val fraction = percent.coerceIn(0, 100) / 100f
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

@Composable
private fun ChargingChip(charging: Boolean?) {
    val (text, tint) = when (charging) {
        true -> "充电中" to QQ3Colors.Success
        false -> "未充电" to QQ3Colors.InkSecondary
        null -> "未知" to QQ3Colors.Neutral
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(QQ3Shapes.Chip))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = QQ3Spacing.sm, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Spacer(Modifier.size(4.dp))
            Text(text, fontSize = 11.sp, color = tint, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * 网格单元：标签在上、数值在下，横向紧凑。
 *
 * [value] 为 null 时显示「—」——未知绝不显示成 0。
 */
@Composable
private fun BatteryCell(label: String, value: String?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.size(6.dp))
        Text(
            value ?: "—",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
        )
    }
}
