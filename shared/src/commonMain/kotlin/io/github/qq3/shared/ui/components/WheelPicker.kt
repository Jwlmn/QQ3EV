package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Type
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 滚轮单项高度。 */
internal val WHEEL_ITEM_HEIGHT: Dp = 40.dp

/** 预约充电时间滚轮的可视高度（5 项）。 */
internal val WHEEL_VISIBLE_HEIGHT: Dp = WHEEL_ITEM_HEIGHT * 5

/**
 * 通用滚轮选择列：滚动停止后吸附到中间项并回写选择，点击某一项则滚动到该项。
 *
 * 不负责弹窗外壳，调用方可以把它放进 [QQ3Dialog]、`AlertDialog` 或普通卡片。
 * 选中项始终是「离视口中心最近的那一项」，与时间选择器保持一致。
 *
 * @param items 选项列表，调用方应保持列表实例稳定，避免每次重组重启自动选择 Effect
 * @param selectedIndex 当前选中项下标
 * @param onSelectIndex 滚动或点击导致选中项变化时回调
 * @param label 选项展示文案
 * @param visibleRows 可视行数；选项较少时可用 3 行，避免弹窗里留白过多
 */
@Composable
fun <T> WheelColumn(
    items: List<T>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visibleRows: Int = 5,
) {
    if (items.isEmpty()) return

    val normalizedSelected = selectedIndex.coerceIn(0, items.lastIndex)
    val itemHeight = WHEEL_ITEM_HEIGHT
    val visibleHeight = itemHeight * visibleRows.coerceAtLeast(1)
    val verticalPadding = (visibleHeight - itemHeight) / 2

    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = normalizedSelected,
    )
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val scope = rememberCoroutineScope()
    val currentOnSelect by rememberUpdatedState(onSelectIndex)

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
            .collect { index -> items.getOrNull(index)?.let { currentOnSelect(index) } }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(visibleHeight),
    ) {
        // 固定在中间的选中高亮条：滚动时高亮不动，文字从它下面经过。
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(QQ3Shapes.Small))
                .background(QQ3Colors.AccentSoft),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            flingBehavior = flingBehavior,
            userScrollEnabled = enabled,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(vertical = verticalPadding),
        ) {
            itemsIndexed(items, key = { index, _ -> index }) { index, value ->
                val active = index == normalizedSelected
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .then(
                            if (enabled) {
                                Modifier.clickable {
                                    currentOnSelect(index)
                                    scope.launch { state.animateScrollToItem(index) }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(value),
                        fontSize = if (active) QQ3Type.BarTitle else QQ3Type.Value,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
                            active -> QQ3Colors.Accent
                            else -> QQ3Colors.InkSecondary
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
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
