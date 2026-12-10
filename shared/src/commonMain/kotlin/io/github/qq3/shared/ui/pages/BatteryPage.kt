package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.chargeDurationMinutes
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.TimeWheel
import io.github.qq3.shared.ui.components.WeekdaySelector
import io.github.qq3.shared.ui.components.batteryColor
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 电量管理页：电量信息 + 充电预约。
 *
 * 布局目标：**一屏看完**，不需要滚动。为此做了这些取舍：
 * - 去掉了「重复日」选择，预约一律按**每天**执行（协议值固定 `1..7`）。
 *   读取到服务端非全周旧计划时也按每天处理，不再提供改星期的入口。
 * - 电量明细从 4 行竖排改为 2×2 网格；大号电量降到 32sp。
 * - 滚轮不再单独占一个分区标题，改由滚轮自带「开始/结束」标签承担。
 *
 * 电量区只展示 QQ3 实车验证过会上报的字段。充电功率与剩余充满时间
 * 目前**没有可信字段**（`/asd/v1/rt/data` 未登记这两个键，
 * `remainingCharge` 在实车样本里是 65535 无效哨兵），
 * 因此不做猜测解析——拿不到就不显示，而不是显示一个假的 0。
 *
 * 预约区语义（来自 SDK 文档）：
 * - 保存会**整条替换**服务端计划，不是增量修改。
 * - 结束时间早于开始时间时视为次日。
 * - 相同时间有全天/零时长歧义，因此本地直接拒绝。
 */
@Composable
fun BatteryPage(
    snapshot: VehicleSnapshot,
    current: ChargeSchedule?,
    busy: Boolean,
    onBack: () -> Unit,
    showBack: Boolean,
    onSave: (ChargeSchedule) -> Unit,
) {
    // 以服务端现有计划为初值；没有计划时用默认值（每天）。
    // 服务端返回的星期为空或非法时回落到每天，避免出现「一天都不选」的死状态。
    var draft by remember(current) {
        mutableStateOf(
            (current ?: ChargeSchedule.Default).let { base ->
                if (base.weekdays.isEmpty()) base.copy(weekdays = EVERY_DAY) else base
            }
        )
    }
    var confirmSave by remember { mutableStateOf(false) }

    val duration = chargeDurationMinutes(draft.startTime, draft.endTime)
    val sameTime = draft.startTime == draft.endTime
    val canSave = !busy && duration != null && draft.weekdays.isNotEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        // 副标题并入顶栏，省掉独立一行
        PageTopBar(
            title = "电量管理",
            subtitle = batterySubtitle(snapshot, current),
            onBack = onBack,
            showBack = showBack,
        )

        // ---- 电量信息 ----
        BatterySection(snapshot)

        // ---- 预约总开关 ----
        Row(
            Modifier
                .fillMaxWidth()
                .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
                .padding(horizontal = QQ3Spacing.md, vertical = QQ3Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("预约充电", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = QQ3Colors.Ink)
                Text(
                    if (draft.masterEnabled) "${weekdaySummary(draft.weekdays)} · 到点自动开始充电"
                    else "预约已关闭，不会自动充电",
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
            Switch(
                checked = draft.masterEnabled,
                onCheckedChange = { draft = draft.copy(masterEnabled = it) },
                enabled = !busy,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = QQ3Colors.Accent,
                ),
            )
        }

        // ---- 充电时段（滚轮自带「开始/结束」标签，不再需要分区标题）----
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

        // 时长 / 跨天提示：只占一行，异常时用告警色
        when {
            sameTime -> Text(
                "开始与结束时间相同，无法确定时长",
                fontSize = 12.sp,
                color = QQ3Colors.Danger,
                modifier = Modifier.fillMaxWidth(),
            )
            draft.weekdays.isEmpty() -> Text(
                "至少选择一个重复日",
                fontSize = 12.sp,
                color = QQ3Colors.Danger,
                modifier = Modifier.fillMaxWidth(),
            )
            duration != null -> {
                val crossesMidnight = duration > 0 && draft.endTime < draft.startTime
                Text(
                    text = "${weekdaySummary(draft.weekdays)} · 共 ${duration / 60} 小时 ${duration % 60} 分" +
                        if (crossesMidnight) "（次日结束）" else "",
                    fontSize = 12.sp,
                    color = QQ3Colors.InkSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // ---- 重复日：7 个紧凑按钮，压在滚轮下方 ----
        WeekdaySelector(
            selected = draft.weekdays,
            onToggle = { day ->
                val next = draft.weekdays.toMutableSet()
                if (!next.add(day)) next.remove(day)
                draft = draft.copy(weekdays = next)
            },
        )

        // ---- 保存 ----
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
                if (busy) "保存中…" else "保存计划",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (canSave) Color.White else QQ3Colors.InkSecondary,
            )
        }

        Spacer(Modifier.height(QQ3Spacing.md))
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("保存预约计划？") },
            text = {
                Text(
                    "将替换服务端现有计划为：\n" +
                        "${weekdaySummary(draft.weekdays)} ${draft.startTime} → ${draft.endTime}，" +
                        "共 ${duration ?: 0} 分钟\n" +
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

/** 协议周值 1..7 = 周一..周日；「每天」即全选。 */
private val EVERY_DAY: Set<Int> = (1..7).toSet()

/**
 * 星期集合 → 人话摘要。
 *
 * 全选说「每天」，工作日说「工作日」，周末说「周末」，其余列出具体星期。
 * 空集说「未选重复日」——调用方另有红色告警，这里只保证文案不空。
 */
private fun weekdaySummary(days: Set<Int>): String = when {
    days.size == 7 -> "每天"
    days == setOf(1, 2, 3, 4, 5) -> "工作日"
    days == setOf(6, 7) -> "周末"
    days.isEmpty() -> "未选重复日"
    else -> days.sorted().joinToString("、") { wire ->
        io.github.qq3.shared.Weekday.fromWire(wire)?.label ?: wire.toString()
    } + " 执行"
}

/**
 * 页头副标题：一眼看出「充没在充」和「预约开没开」。
 *
 * 电量未知时明确说「电量未知」，不拿 0 或空字符串糊过去。
 */
private fun batterySubtitle(snapshot: VehicleSnapshot, current: ChargeSchedule?): String {
    val pct = snapshot.batteryPercent?.let { "$it%" } ?: "电量未知"
    return when {
        snapshot.charging == true -> "充电中 · $pct"
        current == null -> "$pct · 未设置预约"
        current.masterEnabled -> "$pct · 预约已开启"
        else -> "$pct · 预约已关闭"
    }
}

/**
 * 电量信息卡：大号电量 + 进度条 + 2×2 明细网格。
 *
 * 只用 [VehicleSnapshot] 里已实车核对过的字段。缺失一律「—」，
 * 不把未知渲染成 0 或「正常」。
 */
@Composable
private fun BatterySection(snapshot: VehicleSnapshot) {
    val color = batteryColor(snapshot.batteryPercent)

    Column(
        Modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            .padding(QQ3Spacing.md),
    ) {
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
            // 充电状态用胶囊标签：这是本页最需要「一眼看到」的动态信息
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
        // 不依赖 charging 标志做门控——该标志由 chargingFlag 推断，
        // 而这两个字段本身在未充电时就是哨兵值（解析后为 null），
        // 所以「有值即显示」既更简单，也不受标志语义未核实的影响。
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
private fun formatPower(kw: Double): String =
    if (kw < 10) "${((kw * 10).toInt() / 10.0)} kW" else "${kw.toInt()} kW"

/** 剩余时间显示：分钟数 → 「X 小时 Y 分」，不足 1 小时只显示分钟。 */
private fun formatRemain(minutes: Int): String {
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
