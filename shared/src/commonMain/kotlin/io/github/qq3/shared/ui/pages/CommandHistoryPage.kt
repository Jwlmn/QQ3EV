package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.RecentCommand
import io.github.qq3.shared.formatCommandDay
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.RecentCommandRow
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 指令记录二级页（从「我的 → 近期指令」卡片进入）。
 *
 * 本地库全量累积、按天分组、键集分页加载；每行标明来源（手机 / 穿戴）与结果。
 * 与行程记录页保持同一套视觉与交互：日期标题 + 玻璃卡片、下拉刷新、
 * 拉到底后继续下拉加载更早的记录。
 */
@Composable
fun CommandHistoryPage(
    commands: List<RecentCommand>,
    totalCount: Int,
    loading: Boolean,
    loadingMore: Boolean,
    hasMore: Boolean,
    /** 下拉刷新进行中（驱动刷新指示器） */
    refreshing: Boolean,
    nowMillis: Long,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val grouped = remember(commands) {
        commands.groupBy { formatCommandDay(it.timestampMillis) }
    }
    val listState = rememberLazyListState()
    // 同一时间只展开一个原因气泡；列表一开始滚动就收起，避免气泡跟着行一起飘。
    var expandedReason by remember { mutableStateOf<RecentCommand?>(null) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) expandedReason = null
    }

    // ---- 「拉到底后继续下拉」触发加载更多（与行程记录列表同一套手势）----
    //
    // 列表新的在上、旧在下，要加载更早的记录就得继续朝末尾滚（available.y < 0）。
    // 一次滚动手势只触发一次，松手并停稳后（onPostFling）才解除限制。
    val density = LocalDensity.current
    val triggerPx = with(density) { OVERSCROLL_TRIGGER_DP.dp.toPx() }
    var overscrollAccum by remember { mutableFloatStateOf(0f) }
    var triggeredThisGesture by remember { mutableStateOf(false) }

    // 用 rememberUpdatedState 读最新值：nestedScroll connection 被 remember 缓存，
    // 直接捕获会读到创建时的旧值。
    val hasMoreState = rememberUpdatedState(hasMore)
    val loadingMoreState = rememberUpdatedState(loadingMore)
    val onLoadMoreState = rememberUpdatedState(onLoadMore)

    val loadMoreConnection = remember(listState) {
        object : NestedScrollConnection {
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                triggeredThisGesture = false
                overscrollAccum = 0f
                return Velocity.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    available.y < 0 &&
                    !listState.canScrollForward &&
                    hasMoreState.value &&
                    !loadingMoreState.value &&
                    !triggeredThisGesture
                ) {
                    overscrollAccum += -available.y
                    if (overscrollAccum >= triggerPx) {
                        overscrollAccum = 0f
                        triggeredThisGesture = true
                        onLoadMoreState.value()
                    }
                }
                return Offset.Zero
            }
        }
    }

    QQ3PullRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(QQ3Colors.Canvas)
                .nestedScroll(loadMoreConnection),
            contentPadding = PaddingValues(
                start = QQ3Spacing.md,
                end = QQ3Spacing.md,
                bottom = QQ3Spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
            item(key = "topbar") {
                PageTopBar(
                    title = "指令记录",
                    subtitle = "共 $totalCount 条 · 手机 / 穿戴",
                    onBack = onBack,
                    showBack = false,
                )
            }

            if (loading && commands.isEmpty()) {
                item(key = "loading") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = QQ3Colors.Accent)
                    }
                }
            }

            if (commands.isEmpty() && !loading) {
                item(key = "empty") {
                    Text(
                        "暂无指令记录。手机或穿戴端下发车控后会记录在这里。",
                        fontSize = QQ3Type.Label,
                        color = QQ3Colors.InkSecondary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            items(grouped.entries.toList(), key = { it.key }) { (day, dayCommands) ->
                Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                    Text(
                        day,
                        fontSize = QQ3Type.Label,
                        fontWeight = FontWeight.Medium,
                        color = QQ3Colors.InkSecondary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
                            .padding(horizontal = QQ3Spacing.md, vertical = QQ3Spacing.sm),
                    ) {
                        dayCommands.forEachIndexed { index, command ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .height(1.dp)
                                        .background(QQ3Colors.SurfaceMuted),
                                )
                            }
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
                }
            }

            if (commands.isNotEmpty()) {
                item(key = "footer") {
                    CommandHistoryFooter(
                        hasMore = hasMore,
                        loadingMore = loadingMore,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandHistoryFooter(
    hasMore: Boolean,
    loadingMore: Boolean,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> Row(
                horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    color = QQ3Colors.Accent,
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 1.5.dp,
                )
                Text(
                    "正在加载更早的记录…",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }

            hasMore -> Text(
                "下拉加载更多",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
            )

            else -> Text(
                "没有更早的记录了",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.Neutral,
            )
        }
    }
}

/** 触底后继续下拉多远才触发加载（dp），与行程记录列表保持一致。 */
private const val OVERSCROLL_TRIGGER_DP = 32f
