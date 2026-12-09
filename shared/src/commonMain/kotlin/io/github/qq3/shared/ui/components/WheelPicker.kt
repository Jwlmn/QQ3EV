package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private val ITEM_HEIGHT = 40.dp
private const val VISIBLE_ITEMS = 3

/**
 * 滚轮选择器。
 *
 * 自绘实现，不引入第三方库：LazyColumn + snap fling + 中心高亮条。
 * 只显示奇数个条目（默认 3），让中间项天然落在正中。
 */
@Composable
private fun WheelPicker(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 72.dp,
) {
    val state = rememberLazyListState(
        // 让选中项一开始就位于中间
        initialFirstVisibleItemIndex = (selectedIndex - VISIBLE_ITEMS / 2).coerceAtLeast(0),
    )
    val fling = rememberSnapFlingBehavior(lazyListState = state)

    // 滚动停止后回调选中项
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val center = state.firstVisibleItemIndex + VISIBLE_ITEMS / 2
                val idx = center.coerceIn(items.indices)
                if (idx != selectedIndex) onSelect(idx)
            }
    }

    Box(
        modifier = modifier
            .width(width)
            .height(ITEM_HEIGHT * VISIBLE_ITEMS),
        contentAlignment = Alignment.Center,
    ) {
        // 中心高亮条
        Box(
            Modifier
                .fillMaxWidth()
                .height(ITEM_HEIGHT)
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.QQBlueSoft),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = ITEM_HEIGHT),
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(items.size) { i ->
                val isCenter = i == selectedIndex
                Box(
                    Modifier.height(ITEM_HEIGHT).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        items[i],
                        fontSize = if (isCenter) 20.sp else 16.sp,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCenter) QQ3Colors.QQBlueDark else QQ3Colors.InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * 时间滚轮：小时 + 分钟。
 *
 * 分钟以 5 分钟为步长（0,5,...55），共 12 档——符合充电预约的实际精度需求，
 * 也让滚轮更短、更容易选准。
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
                .background(QQ3Colors.Card)
                .padding(vertical = QQ3Spacing.sm, horizontal = QQ3Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            WheelPicker(
                items = (0..23).map { it.toString().padStart(2, '0') },
                selectedIndex = hour,
                onSelect = { onValueChange("${it.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}") },
            )
            Text(":", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
            WheelPicker(
                items = (0..11).map { (it * 5).toString().padStart(2, '0') },
                selectedIndex = minuteIndex,
                onSelect = { onValueChange("${hour.toString().padStart(2, '0')}:${(it * 5).toString().padStart(2, '0')}") },
            )
        }
    }
}

/**
 * 星期多选：7 个圆形按钮。
 *
 * 协议值 1..7 = 周一..周日（实测「每天」为 1,2,3,4,5,6,7）。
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
                    .height(40.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .background(if (on) QQ3Colors.QQBlue else QQ3Colors.CreamSoft)
                    .clickable { onToggle(day.wire) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.label,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else QQ3Colors.InkSecondary,
                )
            }
        }
    }
}
