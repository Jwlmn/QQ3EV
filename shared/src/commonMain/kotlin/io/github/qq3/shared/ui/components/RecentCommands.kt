package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.qq3.shared.CommandRecordOutcome
import io.github.qq3.shared.CommandSource
import io.github.qq3.shared.RecentCommand
import io.github.qq3.shared.formatCommandTime
import io.github.qq3.shared.toUncertainReason
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 近期指令卡：本地保存的最近 [COMMAND_HISTORY_CARD_LIMIT] 条车控记录。
 *
 * 记录只含动作名、结果、时间、来源与失败原因文案；不含 VIN、位置、密码或
 * 服务端原始回执。失败 / 结果未知的记录在结果左侧带一个小图标，点击弹出气泡
 * 查看完整原因。完整历史在二级页分页展示，点击整张卡片进入。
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
    // 同一时间只展开一个原因气泡；状态放在卡片层，各行之间才能互相关闭。
    var expandedReason by remember { mutableStateOf<RecentCommand?>(null) }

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
                    RecentCommandRow(
                        command = command,
                        nowMillis = nowMillis,
                        expanded = expandedReason == command,
                        onToggleExpanded = {
                            expandedReason = if (expandedReason == command) null else command
                        },
                    )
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
    /** 该行原因气泡是否展开；由父组件持有，保证同一时间只开一个。 */
    expanded: Boolean = false,
    onToggleExpanded: (() -> Unit)? = null,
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 图标放在结果左侧而不是右侧：结果文字的右边缘才能保持对齐。
            if (command.reason.isNotBlank() &&
                (command.outcome == CommandRecordOutcome.Failed ||
                    command.outcome == CommandRecordOutcome.Uncertain)
            ) {
                ReasonBadge(
                    failed = command.outcome == CommandRecordOutcome.Failed,
                    // 升级前落库的原因可能是 SDK 内部文案，显示时再翻译一次
                    reason = command.reason.toUncertainReason(command.source),
                    expanded = expanded,
                    onToggle = onToggleExpanded,
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                outcomeText,
                fontSize = QQ3Type.Meta,
                color = outcomeColor,
            )
        }
    }
}

/**
 * 原因图标 + 点击后在其上方弹出的气泡。
 *
 * 图标自己消费点击事件，不会触发整张卡片的「进入二级页」；
 * 气泡是带焦点的 Popup，点外部任意位置即关闭。
 *
 * [Popup] 必须写在图标自己的 [Box] 里面：Compose 以 Popup 的父布局为锚点，
 * 写在外面会以「图标 + 结果文字」整排为锚点，箭头就对不准图标了。
 */
@Composable
private fun ReasonBadge(
    failed: Boolean,
    reason: String,
    expanded: Boolean,
    onToggle: (() -> Unit)?,
) {
    val tint = if (failed) QQ3Colors.Danger else QQ3Colors.Warning
    Box(
        Modifier
            .size(REASON_BADGE_SIZE_DP.dp)
            .clip(CircleShape)
            .background(tint)
            .clickable(onClickLabel = "查看原因") { onToggle?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (failed) "!" else "?",
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )

        if (expanded && onToggle != null) {
            val gapPx = with(LocalDensity.current) { REASON_BUBBLE_GAP_DP.dp.roundToPx() }
            val positionProvider = remember(gapPx) { AboveAnchorPositionProvider(gapPx) }
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = onToggle,
                properties = PopupProperties(focusable = true),
            ) {
                ReasonBubble(
                    title = if (failed) "失败原因" else "结果未知的原因",
                    reason = reason,
                    tint = tint,
                    // 气泡被放到图标下方时，箭头翻到气泡顶部朝上指
                    arrowOnTop = positionProvider.placedBelow,
                )
            }
        }
    }
}

/** 把气泡放在锚点正上方、右边缘与锚点对齐；上方放不下时改放下方。 */
private class AboveAnchorPositionProvider(private val gapPx: Int) : PopupPositionProvider {
    /** 气泡最终是否被放到了锚点下方（上方空间不够时），箭头方向据此翻转。 */
    var placedBelow by mutableStateOf(false)
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxX)
        val above = anchorBounds.top - popupContentSize.height - gapPx
        placedBelow = above < 0
        val y = if (above >= 0) above else anchorBounds.bottom + gapPx
        return IntOffset(x, y)
    }
}

/**
 * 原因气泡：与页面卡片同一套材质——白底、发丝描边、柔和投影。
 *
 * 气泡和箭头用同一个轮廓（[bubbleShape]）绘制，描边与投影连成一体，
 * 不会在箭头根部出现接缝。云母材质需要采样主窗口下方的内容，
 * 而 Popup 在 Android 上是独立窗口，采不到，所以这里不用玻璃。
 */
@Composable
private fun ReasonBubble(
    title: String,
    reason: String,
    tint: Color,
    arrowOnTop: Boolean,
) {
    val density = LocalDensity.current
    val shape = with(density) {
        bubbleShape(
            radiusPx = REASON_BUBBLE_RADIUS_DP.dp.toPx(),
            arrowHalfPx = (REASON_BUBBLE_ARROW_DP / 2).dp.toPx(),
            // 气泡右缘与图标右缘对齐，箭头中心落在 15dp 图标的正中
            arrowCenterFromRightPx = (REASON_BADGE_SIZE_DP / 2).dp.toPx(),
            arrowOnTop = arrowOnTop,
        )
    }
    val arrowHalf = (REASON_BUBBLE_ARROW_DP / 2).dp
    Column(
        Modifier
            .widthIn(max = 240.dp)
            .shadow(10.dp, shape)
            .background(QQ3Colors.Surface, shape)
            .border(1.dp, QQ3Colors.Hairline, shape)
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = if (arrowOnTop) arrowHalf + 9.dp else 9.dp,
                bottom = if (arrowOnTop) 9.dp else arrowHalf + 9.dp,
            ),
    ) {
        Text(
            title,
            fontSize = QQ3Type.Meta,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            reason,
            fontSize = QQ3Type.Label,
            lineHeight = 15.sp,
            color = QQ3Colors.Ink,
        )
    }
}

/**
 * 气泡轮廓：圆角矩形 + 一个朝外的小三角。
 *
 * @param arrowOnTop true 时三角在顶部朝上（气泡挂在图标下方），否则在底部朝下
 * @param arrowCenterFromRightPx 三角中心到右缘的距离
 */
private fun bubbleShape(
    radiusPx: Float,
    arrowHalfPx: Float,
    arrowCenterFromRightPx: Float,
    arrowOnTop: Boolean,
): GenericShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = radiusPx
    val cx = w - arrowCenterFromRightPx
    val tipY = if (arrowOnTop) 0f else h
    // 四个圆角所在的矩形范围
    val top = if (arrowOnTop) arrowHalfPx else 0f
    val bottom = if (arrowOnTop) h else h - arrowHalfPx

    moveTo(r, top)
    if (arrowOnTop) {
        lineTo(cx - arrowHalfPx, top)
        lineTo(cx, tipY)
        lineTo(cx + arrowHalfPx, top)
    }
    lineTo(w - r, top)
    quadraticBezierTo(w, top, w, top + r)
    lineTo(w, bottom - r)
    quadraticBezierTo(w, bottom, w - r, bottom)
    if (!arrowOnTop) {
        lineTo(cx + arrowHalfPx, bottom)
        lineTo(cx, tipY)
        lineTo(cx - arrowHalfPx, bottom)
    }
    lineTo(r, bottom)
    quadraticBezierTo(0f, bottom, 0f, bottom - r)
    lineTo(0f, top + r)
    quadraticBezierTo(0f, top, r, top)
    close()
}

/** 原因图标边长、气泡与图标的间距、圆角、箭头边长（dp）。 */
private const val REASON_BADGE_SIZE_DP = 15
private const val REASON_BUBBLE_GAP_DP = 4
private const val REASON_BUBBLE_RADIUS_DP = 10
private const val REASON_BUBBLE_ARROW_DP = 10

/** 仅用于记录的图标展示，不参与任何逻辑判断。 */
private fun iconForCommand(label: String): IconKind = when {
    label.contains("窗") -> IconKind.Window
    label.contains("寻车") || label.contains("鸣笛") -> IconKind.Horn
    label.contains("空调") -> IconKind.Snowflake
    label.contains("预约") || label.contains("充电") -> IconKind.Plug
    label.contains("锁") -> IconKind.Lock
    else -> IconKind.Clock
}
