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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Type
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 滚轮单项高度。 */
internal val WHEEL_ITEM_HEIGHT: Dp = 40.dp

/** 滚轮可视行数上限：中间选中一行，上下各一行。 */
internal const val WHEEL_MAX_ROWS: Int = 3

/** 预约充电时间滚轮的可视高度（[WHEEL_MAX_ROWS] 行）。 */
internal val WHEEL_VISIBLE_HEIGHT: Dp = WHEEL_ITEM_HEIGHT * WHEEL_MAX_ROWS

/**
 * 未选中项相对居中项的缩放与透明度：相邻一行缩到 [WHEEL_EDGE_SCALE]、淡到 [WHEEL_EDGE_ALPHA]，
 * 中间距离按比例连续过渡，形成真正滚轮的视觉。
 */
internal const val WHEEL_EDGE_SCALE: Float = 0.82f
internal const val WHEEL_EDGE_ALPHA: Float = 0.55f

/**
 * 可视行数：默认 [WHEEL_MAX_ROWS]，最多也不超过它，且不超过选项数。
 *
 * 抽成纯函数便于单测。
 */
internal fun wheelVisibleRows(requested: Int, itemCount: Int): Int =
    requested.coerceAtLeast(1).coerceAtMost(WHEEL_MAX_ROWS).coerceAtMost(itemCount)

/**
 * 把「离视口中心的距离（行数）」换算成边缘进度：居中为 0，相邻一行及以上为 1，
 * 中间连续过渡；缩放与透明度都按它插值。
 */
internal fun wheelEdgeFraction(distanceInRows: Float): Float =
    distanceInRows.coerceIn(0f, 1f)

/**
 * 通用滚轮选择列：滚动停止后吸附到中间项并回写选择，点击某一项则滚动到该项。
 *
 * 不负责弹窗外壳，调用方可以把它放进 [QQ3Dialog]、`AlertDialog` 或普通卡片。
 * 选中项始终是「离视口中心最近的那一项」，与时间选择器保持一致。
 * 文字按离视口中心的距离连续缩放并淡出，滚动时只重绘不重组。
 *
 * @param items 选项列表，调用方应保持列表实例稳定，避免每次重组重启自动选择 Effect
 * @param selectedIndex 当前选中项下标
 * @param onSelectIndex 滚动或点击导致选中项变化时回调
 * @param label 选项展示文案
 * @param visibleRows 可视行数，默认 3 行，最多 3 行且不超过选项数
 */
@Composable
fun <T> WheelColumn(
    items: List<T>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visibleRows: Int = WHEEL_MAX_ROWS,
) {
    if (items.isEmpty()) return

    val normalizedSelected = selectedIndex.coerceIn(0, items.lastIndex)
    val itemHeight = WHEEL_ITEM_HEIGHT
    val visibleHeight = itemHeight * wheelVisibleRows(visibleRows, items.size)
    val verticalPadding = (visibleHeight - itemHeight) / 2

    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = normalizedSelected,
    )
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
    val scope = rememberCoroutineScope()
    val currentOnSelect by rememberUpdatedState(onSelectIndex)
    val currentSelected by rememberUpdatedState(normalizedSelected)
    val programmaticScroll = remember { ProgrammaticScroll() }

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
            .collect { index ->
                // 点击触发的滚动过渡期间不回写中间项，选中值以点击目标为准。
                // 按下标判断而不是 `items[index]?.let`：选项值本身可以为 null
                // （空调时长的「常开」），按值判空会让这一档永远选不中。
                if (!programmaticScroll.isRunning && index != currentSelected && index in items.indices) {
                    currentOnSelect(index)
                }
            }
    }

    // 外部把 selectedIndex 改成别的值（例如空调时长失败回滚）时，
    // 把列表滚到对应项，避免「高亮条停在旧项、蓝色文字却已经是新项」的错位。
    // 用户正在拖动/惯性滚动时不抢手势；滚动停止后 snapshotFlow 会把最终中间项回写。
    LaunchedEffect(normalizedSelected, items) {
        if (items.isEmpty()) return@LaunchedEffect
        // 这次 selectedIndex 变化就是点击过渡的目标，交给 animateScrollToItem 处理；
        // 但若外部在过渡途中又改了选中项，则允许打断并同步到外部值。
        if (programmaticScroll.isRunning && programmaticScroll.target == normalizedSelected) {
            return@LaunchedEffect
        }
        if (state.isScrollInProgress && !programmaticScroll.isRunning) return@LaunchedEffect
        val info = state.layoutInfo
        // 首次布局前不要主动 scrollToItem：LazyListState 的 initialFirstVisibleItemIndex
        // 已经负责初始定位，提前滚动反而会被 snapshotFlow 的首帧读数覆盖。
        if (info.visibleItemsInfo.isEmpty()) return@LaunchedEffect
        val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
        val centered = nearestCenteredIndex(
            itemCenters = info.visibleItemsInfo.map { it.index to (it.offset + it.size / 2) },
            viewportCenter = center,
        )
        if (centered != normalizedSelected) {
            state.scrollToItem(normalizedSelected)
        }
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
                        // 真正的滚轮视觉：按本项中心到视口中心的距离连续缩放并淡出。
                        // 在绘制阶段读取布局偏移，滚动时只重绘不重组。
                        .graphicsLayer {
                            val info = state.layoutInfo
                            val item = info.visibleItemsInfo.find { it.index == index }
                            if (item != null) {
                                val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
                                val itemCenter = item.offset + item.size / 2
                                val fraction = wheelEdgeFraction(
                                    abs(itemCenter - viewportCenter) / itemHeight.toPx(),
                                )
                                val scale = lerp(1f, WHEEL_EDGE_SCALE, fraction)
                                scaleX = scale
                                scaleY = scale
                                alpha = lerp(1f, WHEEL_EDGE_ALPHA, fraction)
                            }
                        }
                        .then(
                            if (enabled) {
                                Modifier.clickable {
                                    // 点击后先回写目标项，再用滚动过渡滚到该项：
                                    // 过渡期间选中值始终是点击目标，立刻点确定也不会选到中间项。
                                    val token = programmaticScroll.begin(index)
                                    currentOnSelect(index)
                                    scope.launch {
                                        try {
                                            state.animateScrollToItem(index)
                                        } finally {
                                            // 动画正常结束或被手势打断：若这次仍是当前过渡，
                                            // 用当前视口中心项校准选中值，避免被跳过的
                                            // snapshotFlow 读数让高亮与选中值永久错位。
                                            if (programmaticScroll.end(token)) {
                                                val info = state.layoutInfo
                                                if (info.visibleItemsInfo.isNotEmpty()) {
                                                    val center =
                                                        (info.viewportStartOffset + info.viewportEndOffset) / 2
                                                    val centered = nearestCenteredIndex(
                                                        itemCenters = info.visibleItemsInfo.map {
                                                            it.index to (it.offset + it.size / 2)
                                                        },
                                                        viewportCenter = center,
                                                    )
                                                    if (centered != null && centered != currentSelected) {
                                                        currentOnSelect(centered)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(value),
                        // 字号统一取选中档，未选中项靠 graphicsLayer 连续缩小，
                        // 避免滚动到一半时字号突然跳变。
                        fontSize = QQ3Type.BarTitle,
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

/**
 * 点击触发的滚动过渡状态。
 *
 * 用代次 token 而不是简单布尔锁：连续快速点击时，前一次动画被取消后
 * 在 finally 里不能把后一次动画的锁误释放掉。
 */
private class ProgrammaticScroll {
    private var token = 0
    var target: Int = -1
        private set

    val isRunning: Boolean get() = target >= 0

    fun begin(index: Int): Int {
        token += 1
        target = index
        return token
    }

    /** @return 本次 token 是否仍是当前过渡；被新点击取代时返回 false。 */
    fun end(token: Int): Boolean {
        if (this.token != token) return false
        target = -1
        return true
    }
}
