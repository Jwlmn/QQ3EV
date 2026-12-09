package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripSettings
import io.github.qq3.shared.formatDistance
import io.github.qq3.shared.formatDuration
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 行驶记录列表页。
 *
 * 每项展示：日期 + 起止时刻 + 「起始地 → 结束地」+ 距离/时长，点击进入轨迹页。
 *
 * 地名由 [AddressResolver] 反查（服务端只给坐标）。解析是异步的，未完成时
 * 用「解析中…」占位，完成后自动刷新——不阻塞列表渲染。
 */
@Composable
fun TripPage(
    settings: TripSettings?,
    trips: List<TripEntry>,
    /** 行程 id → 已解析的地名；缺 key 表示还没解析完 */
    placeNames: Map<String, String>,
    loading: Boolean,
    onBack: () -> Unit,
    showBack: Boolean,
    onRefresh: () -> Unit,
    onOpenTrip: (TripEntry) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(
            title = "行驶记录",
            subtitle = when (settings?.enabled) {
                true -> "记录已开启"
                false -> "记录已关闭"
                null -> "记录状态未知"
            },
            showBack = showBack,
            onBack = onBack,
            trailing = {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(QQ3Shapes.Small))
                        .clickable(onClick = onRefresh),
                    contentAlignment = Alignment.Center,
                ) {
                    QQ3Icon(IconKind.Refresh, QQ3Colors.QQBlue, size = 18.dp)
                }
            },
        )

        if (loading && trips.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().height(120.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = QQ3Colors.QQBlue)
            }
        }

        // ---- 行程列表 ----
        SectionTitle("行程记录")
        if (trips.isEmpty() && !loading) {
            Text(
                "暂无行程记录",
                fontSize = 12.sp,
                color = QQ3Colors.InkSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            // 按日期分组：同一天的多次行程收在同一个日期标题下
            val grouped = trips.groupBy { it.day }
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md)) {
                grouped.forEach { (day, items) ->
                    Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                        Text(
                            day,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = QQ3Colors.InkSecondary,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(QQ3Shapes.Card))
                                .background(QQ3Colors.Card),
                        ) {
                            items.forEachIndexed { index, trip ->
                                if (index > 0) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = QQ3Spacing.md)
                                            .height(1.dp)
                                            .background(QQ3Colors.CreamSoft),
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
            }
        }

        // ---- 记录设置 ----
        if (settings != null) {
            SectionTitle("记录设置")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(QQ3Shapes.Card))
                    .background(QQ3Colors.Card)
                    .padding(QQ3Spacing.md),
                verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            ) {
                InfoLine(
                    "行程记录",
                    when (settings.enabled) {
                        true -> "已开启"
                        false -> "已关闭"
                        null -> "未知"
                    },
                )
                InfoLine(
                    "位置记录",
                    when (settings.positionEnabled) {
                        true -> "已开启"
                        false -> "已关闭"
                        null -> "未知"
                    },
                )
                settings.openTime?.let { InfoLine("开启时间", it) }
            }
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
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
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (startName != null) QQ3Colors.Ink else QQ3Colors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                endName ?: "解析中…",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (endName != null) QQ3Colors.Ink else QQ3Colors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    trip.timeRange,
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
                Text(" · ", fontSize = 11.sp, color = QQ3Colors.InkSecondary)
                Text(
                    formatDistance(trip.mileageKm),
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
                Text(" · ", fontSize = 11.sp, color = QQ3Colors.InkSecondary)
                Text(
                    formatDuration(trip.durationMinutes),
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        if (trip.hasTrack) {
            QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 16.dp)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = QQ3Colors.Ink)
    }
}
