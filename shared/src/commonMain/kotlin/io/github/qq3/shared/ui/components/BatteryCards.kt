package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.Weekday
import io.github.qq3.shared.chargeDurationMinutes
import io.github.qq3.shared.formatMinutes
import io.github.qq3.shared.parseMinutes
import io.github.qq3.shared.weekdaysLabel
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    SectionCard(
        title = "电量",
        modifier = modifier,
        trailing = {
            ChargingStatusPill(snapshot)
        },
    ) {
        BatterySummaryContent(snapshot)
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
 * 充电预约区块：总开关 + 周一至周日多选 + 开始/结束时间选择。
 *
 * - 重复日按协议周值 1..7 传给服务端，至少选择一天；
 * - 开始/结束时间同行展示，点击弹出小时/分钟滚轮；滚动吸附后自动选中
 *   视口中间项，精度到分钟；
 * - 保存会**整条替换**服务端计划，因此保留二次确认；
 * - 结束时间早于开始时间时视为次日；相同时间有全天/零时长歧义，本地拒绝保存。
 *
 * ⚠️ 草稿由调用方持有（切 Tab 会离开组合树，留在这里会丢）。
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
    var editingTime by remember { mutableStateOf<TimeTarget?>(null) }

    val duration = chargeDurationMinutes(draft.startTime, draft.endTime)
    val valid = duration != null && draft.weekdays.isNotEmpty()

    // 总开关已移到卡片标题行（见 ChargeScheduleCard 的 trailing），
    // 这里从重复日与时间参数开始。

    // ---- 周一至周日 ----
    WeekdaySelector(
        selected = draft.weekdays,
        enabled = !busy,
        onToggle = { day ->
            val next = if (day in draft.weekdays) draft.weekdays - day else draft.weekdays + day
            onDraftChange(draft.copy(weekdays = next))
        },
    )

    Spacer(Modifier.height(QQ3Spacing.sm))

    // ---- 开始 / 结束（同一行展示，点击各自弹出滚轮时间选择）----
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        TimeField(
            label = "开始",
            value = draft.startTime,
            enabled = !busy,
            onClick = { editingTime = TimeTarget.START },
            modifier = Modifier.weight(1f),
        )
        QQ3Icon(
            IconKind.ChevronRight,
            QQ3Colors.InkSecondary,
            size = 16.dp,
        )
        TimeField(
            label = "结束",
            value = draft.endTime,
            enabled = !busy,
            onClick = { editingTime = TimeTarget.END },
            modifier = Modifier.weight(1f),
        )
    }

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
                draft.weekdays.isEmpty() -> "请至少选择一天"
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
            color = if (draft.weekdays.isEmpty() || duration == null) {
                QQ3Colors.Danger
            } else {
                QQ3Colors.InkSecondary
            },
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
                        "重复：${weekdaysLabel(draft.weekdays)}\n" +
                        "${draft.startTime} → ${draft.endTime}，" +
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

    editingTime?.let { target ->
        val initial = when (target) {
            TimeTarget.START -> draft.startTime
            TimeTarget.END -> draft.endTime
        }
        TimePickerDialog(
            title = when (target) {
                TimeTarget.START -> "选择开始时间"
                TimeTarget.END -> "选择结束时间"
            },
            initialTime = initial,
            onConfirm = { picked ->
                onDraftChange(
                    when (target) {
                        TimeTarget.START -> draft.copy(startTime = picked)
                        TimeTarget.END -> draft.copy(endTime = picked)
                    }
                )
                editingTime = null
            },
            onDismiss = { editingTime = null },
        )
    }
}

private enum class TimeTarget { START, END }

/** 周一至周日多选：至少选择一天由保存校验负责。 */
@Composable
private fun WeekdaySelector(
    selected: Set<Int>,
    enabled: Boolean,
    onToggle: (Int) -> Unit,
) {
    Column {
        Text(
            "重复",
            fontSize = QQ3Type.Meta,
            fontWeight = FontWeight.Medium,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.height(QQ3Spacing.xs))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Weekday.entries.forEach { day ->
                val active = day.wire in selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(QQ3Shapes.Small))
                        .background(if (active) QQ3Colors.Accent else QQ3Colors.SurfaceMuted)
                        .then(
                            if (enabled) {
                                Modifier.clickable { onToggle(day.wire) }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        day.label,
                        fontSize = QQ3Type.Label,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Color.White else QQ3Colors.InkSecondary,
                    )
                }
            }
        }
    }
}

/**
 * 可点击的时间框：标签与时间同一行，点击弹出滚轮选择器。
 *
 * 宽度由调用方用 `weight` 分配（开始/结束各占一半），因此内部时间文本
 * 用 `weight(1f)` 居中，避免窄屏下标签、时间与箭头挤在一起被截断。
 */
@Composable
private fun TimeField(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(QQ3Colors.SurfaceMuted)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = QQ3Spacing.sm, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = QQ3Type.Meta,
            fontWeight = FontWeight.Medium,
            color = QQ3Colors.InkSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.width(QQ3Spacing.xs))
        Text(
            value,
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Bold,
            color = if (enabled) QQ3Colors.Ink else QQ3Colors.InkSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )
        QQ3Icon(
            IconKind.ChevronDown,
            if (enabled) QQ3Colors.Accent else QQ3Colors.InkSecondary,
            size = 16.dp,
        )
    }
}

/** 滚轮单项高度与可视高度（5 项）：上下各留 2 项的内边距，让中间项居中。 */
private val PICKER_ITEM_HEIGHT = 40.dp
private val PICKER_VISIBLE_HEIGHT = 200.dp
private val PICKER_VERTICAL_PADDING = (PICKER_VISIBLE_HEIGHT - PICKER_ITEM_HEIGHT) / 2

/** 小时 / 分钟选项列表提到顶层，避免每次重组生成新 List 重启自动选择 Effect。 */
private val HOUR_ITEMS = (0..23).toList()
private val MINUTE_ITEMS = (0..59).toList()

/**
 * 小时/分钟双列滚轮选择器弹窗。
 *
 * 滚动停止后自动吸附到中间项并回写选择，不需要再点某一项；
 * 点击某一项则会滚动到该项并选中。
 */
@Composable
private fun TimePickerDialog(
    title: String,
    initialTime: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMinutes = parseMinutes(initialTime) ?: 0
    var hour by remember(initialTime) { mutableStateOf(initialMinutes / 60) }
    var minute by remember(initialTime) { mutableStateOf(initialMinutes % 60) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                Text(
                    formatMinutes(hour * 60 + minute),
                    fontSize = QQ3Type.BarTitle,
                    fontWeight = FontWeight.Bold,
                    color = QQ3Colors.Accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(PICKER_VISIBLE_HEIGHT),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PickerColumn(
                        items = HOUR_ITEMS,
                        selected = hour,
                        onSelect = { hour = it },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    Text(
                        ":",
                        fontSize = QQ3Type.BarTitle,
                        fontWeight = FontWeight.Bold,
                        color = QQ3Colors.InkSecondary,
                    )
                    PickerColumn(
                        items = MINUTE_ITEMS,
                        selected = minute,
                        onSelect = { minute = it },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(formatMinutes(hour * 60 + minute)) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * 计算离视口中心最近的可见项下标。
 *
 * 抽成纯函数便于单测：滚轮的核心就是「中间项即选中项」，
 * 这里把像素换算的差一风险从 Composable 里隔离出来。
 *
 * @param itemCenters 每项 `(下标, 中心像素偏移)`，偏移以内容区起点为 0
 * @param viewportCenter 内容区中心的像素偏移
 */
internal fun nearestCenteredIndex(
    itemCenters: List<Pair<Int, Int>>,
    viewportCenter: Int,
): Int? = itemCenters.minByOrNull { (_, center) -> abs(center - viewportCenter) }?.first

@Composable
private fun PickerColumn(
    items: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = selected.coerceIn(0, items.lastIndex),
    )
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val scope = rememberCoroutineScope()

    // 滚动（含松手吸附）过程中，把离视口中心最近的项回写成选择。
    // 用 snapshotFlow 而不是手势回调：无论是拖动、惯性还是点击滚动，
    // 只要中间项变了都会同步，不会漏掉吸附后的最终位置。
    LaunchedEffect(state, items) {
        snapshotFlow {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            nearestCenteredIndex(
                itemCenters = info.visibleItemsInfo.map { it.index to (it.offset + it.size / 2) },
                viewportCenter = center,
            )
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { index -> items.getOrNull(index)?.let(onSelect) }
    }

    Box(modifier) {
        // 固定在中间的选中高亮条：滚动时高亮不动，文字从它下面经过。
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(PICKER_ITEM_HEIGHT)
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.AccentSoft),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            flingBehavior = flingBehavior,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(vertical = PICKER_VERTICAL_PADDING),
        ) {
            itemsIndexed(items, key = { _, value -> value }) { index, value ->
                val active = value == selected
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(PICKER_ITEM_HEIGHT)
                        .clickable {
                            onSelect(value)
                            scope.launch { state.animateScrollToItem(index) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        value.toString().padStart(2, '0'),
                        fontSize = if (active) QQ3Type.BarTitle else QQ3Type.Value,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) QQ3Colors.Accent else QQ3Colors.InkSecondary,
                    )
                }
            }
        }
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
