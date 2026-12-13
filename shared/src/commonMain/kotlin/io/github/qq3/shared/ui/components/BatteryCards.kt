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
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.chargeDurationMinutes
import io.github.qq3.shared.halfHourSlot
import io.github.qq3.shared.slotToTime
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 电量卡：大号电量 + 电量条 + 2×2 明细网格。**只负责「现在」**。
 *
 * ## 为什么拆成两张卡（曾经是一张「电量与充电」）
 *
 * 合并的初衷是「电量是现在、预约是接下来」，两者一起读更连贯。但控制页把
 * 空调卡压成方卡之后，纵向空间不再是瓶颈，横向空白反而更明显：预约区只提供
 * 一个开关加两行时间，却占满整行，看起来像被拉长的空盒子。
 *
 * 拆开后预约充电独立成卡、与空调方卡并排——同一行里「空调」与「预约充电」
 * 都是**长期生效的设置**，「电量」是**当下读数**，按这个维度分组比按原先的
 * 「同一件事的两面」更说得通，也少占一整行高度。
 *
 * ## 电量字段口径
 *
 * 只展示 QQ3 实车验证过会上报的字段。充电功率与剩余充满时间目前**没有可信字段**
 * （`/asd/v1/rt/data` 未登记这两个键，`remainingCharge` 在实车样本里是 65535
 * 无效哨兵），解析层已把它们过滤成 null，这里「拿不到就不显示」，
 * 而不是显示一个假的 0。
 *
 * ## 为什么没有「停止 / 立即充电」开关
 *
 * 充电启停需要控制凭证，而 2026-12-13 带有效凭证实测仍被服务端以 `A08980` 拒绝
 * （同一个凭证寻车能过）。一个点了必然失败、还要先输密码的按钮只会让人以为
 * 密码输错了，所以不放进界面。结论见 `ControlAction` 的类注释。
 */
@Composable
fun BatteryCard(
    snapshot: VehicleSnapshot,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = "电量", modifier = modifier) {
        BatteryBlock(snapshot)
    }
}

/**
 * 预约充电卡：总开关 + 开始 / 结束时间 + 时长反馈 + 「保存计划」。
 *
 * ⚠️ [draft] 由调用方持有：控制页切 Tab 会离开组合树，状态留在本层会丢。
 * ⚠️ [draft] 为 null 表示服务端计划还没读到——此时整张卡显示一行说明，
 * 而不是渲染一份捏造的表单：用户可能照着它保存，把车端设置覆盖掉。
 */
@Composable
fun ChargeScheduleCard(
    draft: ChargeSchedule?,
    busy: Boolean,
    /** 草稿与车端计划是否已不同；为 true 时出现「保存计划」。 */
    dirty: Boolean,
    onDraftChange: (ChargeSchedule) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = "预约充电",
        modifier = modifier,
        // 总开关提到标题行：它是这张卡最常用的动作，原先单独占一行
        // （还要配一句「每天自动充电」副标题）既费高度又没说新东西。
        // 位置已经表达了「开关管这张卡」，副标题因此一并删掉。
        trailing = if (draft == null) null else {
            {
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
        },
    ) {
        if (draft == null) {
            // 读不到计划时说清楚「没读到」，避免用户以为预约被关掉了
            Text(
                "暂未读取到车端计划",
                fontSize = QQ3Type.Label,
                color = QQ3Colors.InkSecondary,
            )
        } else {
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
 * - 结束时间早于开始时间时视为次日（时长按跨天计算，界面上不再额外标注）。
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

    // 总开关已移到卡片标题行（见 ChargeScheduleCard 的 trailing），
    // 这里直接从时间参数开始，不再占用一整行。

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

    // ---- 时长反馈 + 内联保存 ----
    //
    // 保存原来是一个占满卡片宽度的 44dp 大按钮，只在「与车端不一致」时出现。
    // 它一出现就把卡片顶高约 60dp，而控制页底部余量只有约 36dp——
    // 2026-12-10 实测：一改时间整页就开始滚动，正在看的按钮位置发生位移。
    //
    // 改为与时长同一行的**文字按钮**：这一行本来就在（放「共 X 小时」），
    // 右侧多两个字不增加任何高度，改时间不会再让页面跳动。
    //
    // 为什么保留确认弹窗而不是直接保存：保存是**整条替换**服务端计划，
    // 不可撤销，且会立刻改变车辆的自动充电行为，值得一次确认。
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            // 文案要极简：这一行右侧要多放「保存」，半宽卡里放不下长句。
            // 实测「共 7 小时 30 分」会被裁成「共 7 小时 30」（2026-12-10 真机），
            // 因此缩写为「7小时30分」，省略「共」；整点时连分钟都不写。
            // 跨 0 点时不再标注「（次日）」：时长已按跨天计算，标注只会让文案变长。
            when {
                duration == null -> "起止时间相同"
                else -> buildString {
                    append(duration / 60)
                    append(" 小时")
                    if (duration % 60 != 0) {
                        append(' ')
                        append(duration % 60)
                        append(" 分")
                    }
                }
            },
            fontSize = QQ3Type.Label,
            // 异常态换告警色并说明原因，不等到点保存才拦——
            // 那时用户已经忘了自己改了什么。
            color = if (duration == null) QQ3Colors.Danger else QQ3Colors.InkSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )

        // 保存只在脏的时候出现；干净时不占位，这一行只剩时长。
        if (dirty) {
            Spacer(Modifier.width(QQ3Spacing.sm))
            // 不可保存时用灰色且不可点，而不是让按钮消失：
            // 消失会让用户以为「我的改动不算数」，灰色则说明「还差一个条件」。
            val canSave = !busy && valid
            Text(
                when {
                    busy -> "保存中…"
                    canSave -> "保存"
                    else -> "无法保存"
                },
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = if (canSave) QQ3Colors.Accent else QQ3Colors.InkSecondary.copy(alpha = 0.5f),
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .then(
                        if (canSave) Modifier.clickable { confirmSave = true }
                        else Modifier
                    )
                    // 横向内边距给足命中区，纵向靠 Row 的行高——
                    // 不加垂直内边距是为了不撑高这一行（那正是本次要解决的问题）。
                    // 不使用垂直内边距：这行高度由左侧 12sp 时长文字决定，
                    // 保存用 12sp 与之同高即可。实测加 2dp 垂直内边距会让整行
                    // 高 14px，一改时间页面就轻微抖动（2026-12-10 真机对比）。
                    // 命中区靠横向 8dp 内边距 + Row 自身行高，足够手指点。
                    .padding(horizontal = QQ3Spacing.sm),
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
        //
        // ⚠️ 这 30dp 是**最紧的一列**能容下的上限：预约卡改成与空调方卡并排后，
        // 一行只剩约 150dp，「标签 30 + 时间框 130」正好贴边。因此时间框内部
        // 改成弹性宽度（见下方），保证窄屏或大字号时优先压缩数字区，
        // 而不是让整行溢出卡片。
        Text(
            label,
            fontSize = QQ3Type.Meta,
            fontWeight = FontWeight.Medium,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.width(QQ3Spacing.xs))

        Row(
            Modifier
                .weight(1f)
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
                // 15sp 而不是原来的 18sp：预约卡与空调方卡并排后，这一行只剩
                // 约 143dp，「标签 + 两个按钮 + 五个字符」放不下 18sp。
                // 实测 18sp + weight 时数字被裁成「00:0」（2026-12-10 真机截图）。
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Bold,
                color = QQ3Colors.Ink,
                // 让「08:00」与「11:30」占同样宽，按钮不会左右跳。
                //
                // 这里用 weight 而不是固定 72dp：预约卡与空调方卡并排后，
                // 单行可用宽度降到约 150dp，固定值必然溢出。weight 让数字区
                // 随卡片伸缩——宽屏上仍接近原来的 72dp 观感，
                // 窄屏/大字号时先压数字区，保证「− 08:00 +」始终在同一行。
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp),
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

/** 小加减按钮：26dp 方块，够大能点、够小不抢视线。 */
@Composable
private fun MiniStepButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(if (enabled) QQ3Colors.Surface else Color.Transparent)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            fontSize = QQ3Type.Glyph,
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
                fontSize = QQ3Type.Display,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Text(
                text = if (snapshot.batteryPercent == null) "" else "%",
                // 单位与大数字配套用 [QQ3Type.Value]：与空调温度框的「℃」同档，
                // 两处都是「32 + 单位」的组合，字号必须一致。
                fontSize = QQ3Type.Value,
                color = color,
                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            // 充电状态用胶囊标签：这是本卡最需要「一眼看到」的动态信息。
            // 功率也放在这个标签里（而不是另起一行）：功率 = 电压 × 电流，
            // 高压系统上电后任何状态都有值；剩余时间则只在充电中追加。
            ChargingChip(
                charging = snapshot.charging,
                powerText = snapshot.batteryPowerKw?.let { formatPower(it) },
                remainText = (snapshot.fastChargeRemainMinutes ?: snapshot.chargeRemainMinutes)
                    ?.let { formatRemain(it) },
            )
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

        // 电池电压 / 电流：固定一行，始终占位（与只在充电时才有内容的标签不同）。
        // 这是电池端读数，不是桩端输出。车辆高压系统休眠时上报 0（无读数），
        // 解析层已置 null，这里显示「—」而不是「0 V」。
        Spacer(Modifier.height(QQ3Spacing.xs))
        Row(Modifier.fillMaxWidth()) {
            BatteryCell(
                "电池电压",
                snapshot.batteryVoltage?.let { formatVoltage(it) },
                Modifier.weight(1f),
            )
            BatteryCell(
                "电池电流",
                snapshot.batteryCurrent?.let { formatCurrent(it) },
                Modifier.weight(1f),
            )
        }

        // 剩余时间不单独占一行：由电量百分比右侧的充电标签承载（见 [ChargingChip]）。
        // 理由见下方 ChargingChip 注释。
    }
}

/**
 * 功率显示：符号与上报相反（上报正=放电），即**耗电为负、充电为正**，与电流一致。
 * 绝对值小于 10kW 保留一位小数，其余取整——避免「7.0 kW」这种虚假精度。
 */
internal fun formatPower(kw: Double): String {
    val shown = -kw
    val magnitude = kotlin.math.abs(shown)
    val body = if (magnitude < 10) "${((magnitude * 10).toInt() / 10.0)}" else "${magnitude.toInt()}"
    return if (shown < 0) "-$body kW" else "$body kW"
}

/**
 * 电压显示：一位小数并去掉尾零——实测 306.1 V 需要小数，而 400 V 不写成「400.0」。
 */
internal fun formatVoltage(v: Double): String = "${formatReading(v)} V"

/**
 * 电流显示：一位小数，**符号与车辆上报相反**。
 *
 * 车辆上报的口径是正=放电（开空调 +4.5）、负=充电（快充 −59.3）。
 * 界面按用户习惯反过来显示：**耗电为负、充电为正**。
 * 翻转只发生在显示这一层，[VehicleSnapshot.batteryCurrent] 保留上报原值。
 */
internal fun formatCurrent(a: Double): String = "${formatReading(-a)} A"

/** 一位小数并去掉尾零：306.1 保持不变，400 不写成「400.0」。 */
private fun formatReading(value: Double): String {
    val scaled = (value * 10).let { if (it >= 0) kotlin.math.floor(it + 0.5) else kotlin.math.ceil(it - 0.5) } .toLong()
    val negative = scaled < 0
    val absScaled = kotlin.math.abs(scaled)
    val whole = absScaled / 10
    val tenth = absScaled % 10
    val body = if (tenth == 0L) "$whole" else "$whole.$tenth"
    return if (negative && absScaled != 0L) "-$body" else body
}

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

/**
 * 充电状态标签，可附带「功率 · 剩余时间」。
 *
 * ## 为什么功率与剩余时间并进标签，而不是单独一行
 *
 * 剩余时间只在**充电中**才有值，原先的做法是一行「充电功率 / 剩余充满」，
 * 充电时才凭空长出来——控制页因此多出约 91px。实测（2026-12-10 真机）
 * 本页在「未充电」时余量只剩约 39px，这一行一出现就刚好触发滚动，
 * 整页会跟着上移十几 dp，用户正在看的按钮位置发生位移。
 *
 * 并入标签后有几处收益：
 * - 高度恒定，充电与否都不影响布局（不再有「一充电就抖一下」）
 * - 几个信息本就是同一条因果链：**是否在充电** → 功率多少 → 还要多久
 *
 * ## 功率在任何状态都显示
 *
 * 功率 = 电压 × 电流（电池端净功率），高压系统上电后未充电也有值，所以标签
 * 在未充电时也会带上功率，例如「未充电 · -1.3 kW」。车辆休眠时电压电流无读数，
 * 标签退回只有「未充电」。
 *
 * 标签内用 `·` 分隔并整体 `maxLines = 1`：极端字号下宁可标签变宽，
 * 也不换行撑高这一行（换行会再次引入高度变化）。
 */
@Composable
private fun ChargingChip(
    charging: Boolean?,
    powerText: String? = null,
    remainText: String? = null,
) {
    val base = when (charging) {
        true -> "充电中"
        false -> "未充电"
        null -> "未知"
    }
    // 功率任何状态都追加（未充电时是耗电功率）；剩余时间只在真的充电时追加——
    // 未插枪时该值本就是 null，但即便有残留值也不该出现在「未充电」标签里。
    val detail = listOfNotNull(powerText, if (charging == true) remainText else null)
        .joinToString(" · ")
    val text = if (detail.isEmpty()) base else "$base · $detail"
    val tint = when (charging) {
        true -> QQ3Colors.Success
        false -> QQ3Colors.InkSecondary
        null -> QQ3Colors.Neutral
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
            Text(
                text,
                fontSize = QQ3Type.Meta,
                color = tint,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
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
        Text(label, fontSize = QQ3Type.Label, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.size(6.dp))
        Text(
            value ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
        )
    }
}
