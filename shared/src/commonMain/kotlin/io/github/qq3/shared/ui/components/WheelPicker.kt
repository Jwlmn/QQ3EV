package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import kotlin.math.abs
import kotlin.math.roundToInt

private val ITEM_HEIGHT = 36.dp

/** 可见行数（奇数），中间那行即选中项 */
private const val VISIBLE_ROWS = 3

/**
 * 计算拖动结束后应落在哪一项。
 *
 * 抽成纯函数便于单测——首版的差一错误就是在这类坐标换算里产生的。
 *
 * @param current 当前选中下标
 * @param dragPx 累计拖动像素（向下为正）
 * @param itemPx 单行像素高度
 * @param lastIndex 末项下标
 */
fun resolveWheelIndex(current: Int, dragPx: Float, itemPx: Float, lastIndex: Int): Int {
    if (itemPx <= 0f) return current
    // 向上拖（dragPx < 0）→ 内容上移 → 下标增大
    val shift = (-dragPx / itemPx).roundToInt()
    return (current + shift).coerceIn(0, lastIndex)
}

/**
 * 滚轮选择器（自绘）。
 *
 * 不用 LazyColumn + snap fling：那种实现需要精确换算 firstVisibleItemIndex
 * 与 contentPadding 的关系，极易出现差一，且首次组合会误触发一次回调。
 * 这里改为「固定 3 行 + 拖动位移 + 松手吸附」，行为完全可预测。
 */
@Composable
private fun WheelPicker(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 72.dp,
) {
    val density = LocalDensity.current
    val itemPx = with(density) { ITEM_HEIGHT.toPx() }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .width(width)
            .height(ITEM_HEIGHT * VISIBLE_ROWS)
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        // 中心高亮条（在文字下层）
        Box(
            Modifier
                .fillMaxWidth()
                .height(ITEM_HEIGHT)
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.AccentSoft),
        )

        // 可见行：用「中心对齐 + 显式纵向偏移」定位，不依赖 Column 的溢出排列行为。
        // 之前用 Column + Arrangement.Center 渲染 5 行时，溢出内容的排布与预期差一行，
        // 导致高亮框落在选中项上方。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = dragOffset },
        ) {
            for (offset in -2..2) {
                val idx = selectedIndex + offset
                val isCenter = offset == 0
                val label = items.getOrNull(idx)
                if (label == null) continue
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .offset(y = ITEM_HEIGHT * offset)
                        .height(ITEM_HEIGHT)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontSize = if (isCenter) 20.sp else 15.sp,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCenter) QQ3Colors.AccentStrong else QQ3Colors.InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // 手势层：盖在最上面接收拖动
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(selectedIndex, items.size) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            val next = resolveWheelIndex(
                                current = selectedIndex,
                                dragPx = dragOffset,
                                itemPx = itemPx,
                                lastIndex = items.lastIndex,
                            )
                            dragOffset = 0f
                            if (next != selectedIndex) onSelect(next)
                        },
                        onDragCancel = { dragOffset = 0f },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            dragOffset += dy
                            // 限制在 ±2 行内，避免拖飞
                            val limit = itemPx * 2
                            if (dragOffset > limit) dragOffset = limit
                            if (dragOffset < -limit) dragOffset = -limit
                        },
                    )
                },
        )
    }
}

/**
 * 时间滚轮：小时 + 分钟。
 *
 * 分钟以 5 分钟为步长（0,5,...55），符合充电预约的实际精度需求。
 */
@Composable
fun TimeWheel(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String,
) {
    val hour = value.substringBefore(":").toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minute = value.substringAfter(":", "0").toIntOrNull()?.coerceIn(0, 59) ?: 0
    val minuteIndex = (minute / 5).coerceIn(0, 11)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            fontSize = 12.sp,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.padding(bottom = QQ3Spacing.sm),
        )
        Row(
            Modifier
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Surface)
                .padding(vertical = QQ3Spacing.sm, horizontal = QQ3Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            WheelPicker(
                items = (0..23).map { it.toString().padStart(2, '0') },
                selectedIndex = hour,
                onSelect = { h ->
                    onValueChange(
                        "${h.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
                    )
                },
            )
            Text(":", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
            WheelPicker(
                items = (0..11).map { (it * 5).toString().padStart(2, '0') },
                selectedIndex = minuteIndex,
                onSelect = { mi ->
                    onValueChange(
                        "${hour.toString().padStart(2, '0')}:${(mi * 5).toString().padStart(2, '0')}"
                    )
                },
            )
        }
    }
}

/**
 * 星期多选：7 个紧凑按钮。
 *
 * 协议值 1..7 = 周一..周日（实测「每天」为 1,2,3,4,5,6,7）。
 * 高度压到 32dp：电量管理页要在一屏内同时容纳电量信息与预约表单，
 * 这里不能再占 40dp。横向 7 等分，热区仍是整块，误触风险低。
 */
@Composable
fun WeekdaySelector(
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        io.github.qq3.shared.Weekday.entries.forEach { day ->
            val on = day.wire in selected
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .background(if (on) QQ3Colors.Accent else QQ3Colors.SurfaceMuted)
                    .clickable { onToggle(day.wire) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.label,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else QQ3Colors.InkSecondary,
                )
            }
        }
    }
}
