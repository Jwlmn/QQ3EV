package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripSettings
import io.github.qq3.shared.formatDistance
import io.github.qq3.shared.formatDuration
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 天地图 Key 未配置或未通过验证时，行程 Tab 的禁用占位页。 */
@Composable
fun TripDisabledPage(onOpenMapSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = QQ3Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        QQ3Icon(IconKind.Location, QQ3Colors.InkSecondary, size = 36.dp)
        Spacer(Modifier.height(QQ3Spacing.md))
        Text(
            "行程功能未启用",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.SemiBold,
            color = QQ3Colors.Ink,
        )
        Spacer(Modifier.height(QQ3Spacing.sm))
        Text(
            "请先在「我的 → 地图」正确配置并验证天地图 Key",
            fontSize = QQ3Type.Label,
            color = QQ3Colors.InkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(QQ3Spacing.lg))
        Button(
            onClick = onOpenMapSettings,
            shape = RoundedCornerShape(QQ3Shapes.Button),
            colors = ButtonDefaults.buttonColors(
                containerColor = QQ3Colors.Accent,
                contentColor = Color.White,
            ),
        ) {
            Text("去配置")
        }
    }
}

/**
 * 行程记录列表页。
 *
 * 每项展示：日期 + 起止时刻 + 「起始地 → 结束地」+ 距离/时长，点击进入轨迹页。
 *
 * 地名由 `AddressResolver` 反查（服务端只给坐标）。解析是异步的，未完成时
 * 用「解析中…」占位，完成后自动刷新——不阻塞列表渲染。
 *
 * ## 为什么用 LazyColumn
 *
 * 历史会一直累积（本地库保留全部），一年就是 700+ 条、每项还带一段轨道的
 * 引用。`Column + verticalScroll` 会一次性组合全部子项，越用越慢；
 * LazyColumn 只组合视口内的项，且为「触底加载更多」提供了位置信号。
 *
 * ## 触底加载
 *
 * 滚动到「倒数第 [PREFETCH_DISTANCE] 项」时就预取下一页，而不是等真正触底——
 * 用户滑到底时数据通常已经在路上了，不会看到一段空白等待。
 */
@Composable
fun TripPage(
    settings: TripSettings?,
    trips: List<TripEntry>,
    /** 行程 id → 已解析的地名；缺 key 表示还没解析完 */
    placeNames: Map<String, String>,
    /** 首屏加载中（本地无数据可显示时才为 true） */
    loading: Boolean,
    /** 正在加载下一页 */
    loadingMore: Boolean,
    /** 本地是否还有更早的行程 */
    hasMore: Boolean,
    /** 云端同步中（不阻塞列表，只在顶栏提示） */
    syncing: Boolean,
    /** 下拉刷新进行中（驱动刷新指示器） */
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenTrip: (TripEntry) -> Unit,
) {
    // 行程按日期分组后作为 LazyColumn 的条目：
    // 每组渲染「日期标题 + 一张卡片」，而不是把每条行程都摊平成顶层项——
    // 卡片是玻璃材质，让一天的行程共享同一张卡，滚动时玻璃合成次数按天计。
    val grouped = remember(trips) { trips.groupBy { it.day } }
    val listState = rememberLazyListState()

    // ---- 「拉到底后继续下拉」触发加载更多 ----
    //
    // 触发条件（三个必须同时成立）：
    // 1. 列表已经滑到最底（canScrollForward == false）——先要「拉到底」；
    // 2. 用户还在继续朝更早的方向拉（见下方 available.y 的符号说明）——再要「继续拉」；
    // 3. 累积距离超过 OVERSCROLL_TRIGGER_DP ——避免到底时手指的轻微抖动就触发。
    //
    // 为什么不预取（距末尾 N 项就加载）：那样用户根本看不到「到底」这个边界，
    // 数据总在滑到底之前就补齐了，分页与加载动画都失去意义（实测就是这样，
    // 首屏 7 天时一打开就自动追加下一页）。
    //
    // ⚠️ available.y 的符号：Compose 嵌套滚动里**正值表示向列表开头滚**
    // （手指向下拖、露出更早的内容之前的部分），**负值表示向列表末尾滚**
    // （手指向上拖）。本列表新的在上，要加载"更早"的行程就得继续朝末尾滚，
    // 也就是 available.y < 0 —— 早期实现误写成 > 0，导致手势永远满足不了条件、
    // 加载从不触发（实机验证时确认过）。
    //
    // 累积量在反向滚动（占位，见 else 分支）时清零：用户改变主意往回滑了，
    // 下次再拉到阈值要重新积累，而不是拿着上次的余量立刻触发。
    val density = LocalDensity.current
    val triggerPx = with(density) { OVERSCROLL_TRIGGER_DP.dp.toPx() }
    var overscrollAccum by remember { mutableFloatStateOf(0f) }

    /**
     * 本次手势是否已经触发过一次加载。
     *
     * ## 为什么需要这个限制
     *
     * 实测：不加它时，一次快速甩动（惯性仍然朝末尾）会在同一段手势里
     * 连续累积超过阈值，`onLoadMore()` 被反复调用 —— 结果是一路加载到底，
     * 用户完全看不到「停下 → 转圈 → 追加」的节奏，分页形同虚设。
     *
     * 复位时机是**一次滚动彻底结束**（onPostFling 收尾，即手指抬起 + 惯性停住）。
     * 这样才能形成「拉到底 → 再拉一次 → 加载一批」的一对一关系：
     * 同一个手势里无论拉多远都只加载一次。
     *
     * ⚠️ 不要在 onPreScroll 里按方向复位——用户到底后通常是**继续向上拖**，
     * 不会产生朝更新方向的分量，那样限制会一直锁死、之后再拉永远不触发
     * （这个坑实机验证时踩过：加方向复位后第二次拉完全没反应）。
     */
    var triggeredThisGesture by remember { mutableStateOf(false) }

    // 用 rememberUpdatedState 读最新值：nestedScroll connection 被 remember 缓存，
    // 直接捕获 hasMore / loadingMore 会读到创建时的旧值（表现为一直重复触发或从不触发）。
    val hasMoreState = rememberUpdatedState(hasMore)
    val loadingMoreState = rememberUpdatedState(loadingMore)
    val onLoadMoreState = rememberUpdatedState(onLoadMore)

    val loadMoreConnection = remember(listState) {
        object : NestedScrollConnection {
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // 一次滚动（拖拽 + 惯性）彻底结束：解除限制，允许下一次拉动加载。
                triggeredThisGesture = false
                overscrollAccum = 0f
                return Velocity.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // 只处理用户手势；程序触发的滚动（如 smoothScrollToItem）不参与
                if (source == NestedScrollSource.UserInput &&
                    available.y < 0 &&                       // 方向：继续朝更早的方向拉
                    !listState.canScrollForward &&           // 位置：已经到底
                    hasMoreState.value &&
                    !loadingMoreState.value &&
                    !triggeredThisGesture                    // 本次手势还没触发过
                ) {
                    overscrollAccum += -available.y
                    if (overscrollAccum >= triggerPx) {
                        overscrollAccum = 0f
                        triggeredThisGesture = true          // 锁住，本次滚动手势内不再触发
                        onLoadMoreState.value()
                    }
                }
                // 返回 Zero：不消费滚动量，把手势留给系统 overscroll 效果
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
                    title = "行程记录",
                    subtitle = when {
                        syncing -> "正在同步…"
                        settings?.enabled == true -> "记录已开启"
                        settings?.enabled == false -> "记录已关闭"
                        else -> "记录状态未知"
                    },
                    // Tab 根页面：没有上级页面，不显示返回按钮
                    showBack = false,
                    onBack = {},
                )
            }

            if (loading && trips.isEmpty()) {
                item(key = "loading") {
                    Row(
                        Modifier.fillMaxWidth().height(120.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = QQ3Colors.Accent)
                    }
                }
            }

            // 不再加「行程记录」二级标题：本页只有记录列表这一个内容块，
            // 顶栏标题「行程记录」已说明页面身份，日期分组本身又承担了分组作用，
            // 再挂一行标题纯属重复，还多占 26dp。
            if (trips.isEmpty() && !loading) {
                item(key = "empty") {
                    Text(
                        "暂无行程记录",
                        fontSize = QQ3Type.Label,
                        color = QQ3Colors.InkSecondary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 按日期分组：同一天的多次行程收在同一个日期标题下
            items(grouped.entries.toList(), key = { it.key }) { (day, dayTrips) ->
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
                            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card)),
                    ) {
                        dayTrips.forEachIndexed { index, trip ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = QQ3Spacing.md)
                                        .height(1.dp)
                                        .background(QQ3Colors.SurfaceMuted),
                                )
                            }
                            TripRow(
                                trip = trip,
                                startName = placeNames["${trip.id}:start"],
                                endName = placeNames["${trip.id}:end"],
                                onClick = { onOpenTrip(trip) },
                            )
                        }
                    }
                }
            }

            // 页脚：加载态 / 提示 / 已到底
            item(key = "footer") {
                TripListFooter(
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    isEmpty = trips.isEmpty(),
                )
            }
        }
    }
}

/**
 * 页脚：加载态 / 提示 / 已到底。
 *
 * 「已到底」必须显式说出来——没有它，用户滑到最后看到一片空白，
 * 无法区分「没有更早的记录了」和「加载失败了」。
 *
 * 「下拉加载更多」而不是「上滑」：本列表新的在上、旧在下，
 * 手势方向是**向下拉**才能露出更早的记录。文案要跟手势一致。
 */
@Composable
private fun TripListFooter(
    hasMore: Boolean,
    loadingMore: Boolean,
    isEmpty: Boolean,
) {
    if (isEmpty) return

    // 加载中时页脚比常态高一点：给动画留出呼吸空间，
    // 也让「正在加载」在视觉上是个明确的状态切换，而不是一行静止文字。
    val height = if (loadingMore) 64.dp else 56.dp

    Box(
        Modifier.fillMaxWidth().height(height),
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
                Text("正在加载更早的记录…", fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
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

/**
 * 单条行程：左边起终点连线示意，右边起终点名 + 时间 + 距离。
 *
 * 地名未解析完时显示「解析中…」而不是空白——用户能看出是在加载而非无数据。
 */
@Composable
private fun TripRow(
    trip: TripEntry,
    startName: String?,
    endName: String?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = QQ3Spacing.md, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 起终点视觉：绿点 → 竖虚线 → 红点，呼应地图上的起终点配色
        Column(
            Modifier.width(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(QQ3Colors.Success))
            Box(
                Modifier
                    .padding(vertical = 2.dp)
                    .width(1.dp)
                    .height(14.dp)
                    .background(QQ3Colors.Neutral),
            )
            Box(Modifier.size(7.dp).clip(CircleShape).background(QQ3Colors.Danger))
        }

        Spacer(Modifier.width(QQ3Spacing.sm))

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                startName ?: "解析中…",
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = if (startName != null) QQ3Colors.Ink else QQ3Colors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                endName ?: "解析中…",
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = if (endName != null) QQ3Colors.Ink else QQ3Colors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    trip.timeRange,
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
                Text(" · ", fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
                Text(
                    formatDistance(trip.mileageKm),
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
                Text(" · ", fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
                Text(
                    formatDuration(trip.durationMinutes),
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        if (trip.hasTrack) {
            QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 16.dp)
        }
    }
}

/**
 * 触底后继续下拉多远才触发加载（dp）。
 *
 * 32dp 是实测调出来的：真正到底之后，手指继续上拖时嵌套滚动上报的
 * `available.y` 已被阻尼压缩得比较小（一次 400ms 的拖拽通常只累积到
 * 20~40dp），阈值取 64dp 时手感变成「拉了很久都不动」。
 * 32dp 约等于一次有意识的短促下拉，既够明确又不会让人反复拉。
 *
 * 设成 0 会让「到底时手指的轻微抖动」也触发加载，等于没有阈值。
 */
private const val OVERSCROLL_TRIGGER_DP = 32f
