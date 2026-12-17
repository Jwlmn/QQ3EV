package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.GeoCoord
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripTrack
import io.github.qq3.shared.formatDistance
import io.github.qq3.shared.formatDuration
import io.github.qq3.shared.hhmm
import io.github.qq3.shared.platform.TripTrackMap
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 轨迹点序列化为 renderTrack 期望的 [{lon,lat},...] JSON 数组字符串。 */
private fun trackJsonOf(track: TripTrack): String = track.points.joinToString(
    prefix = "[",
    postfix = "]",
    separator = ",",
) { p ->
    // 领域模型是 GCJ02；天地图使用 WGS84/CGCS2000，在序列化边界转换。
    val wgs = GeoCoord.gcj02ToWgs84(p.lon, p.lat)
    """{"lon":${wgs.lon},"lat":${wgs.lat}}"""
}

/**
 * 单次行程的轨迹详情页（从行程记录列表点击进入）。
 *
 * 展示：起止时刻 + 起终点地名 + 距离/时长 + 轨迹地图。
 * 地图由平台 actual（TripTrackMap）内嵌 WebView 渲染天地图 JS API。
 *
 * ⚠️ 布局必须保持「地图不在任何可滚动容器里」。
 * 早期版本整页套 `verticalScroll`、地图卡片在里面，实测（Android 17 /
 * WebView 158）表现为：手指在地图上拖动，轨迹纹丝不动，页面也不滚——
 * 父级 scroll 在边界处仍然消费 ACTION_MOVE，把 pan 手势吞掉了；
 * 双指缩放同理（pinch 中途 pointer 被抢走，放大一半就断）。
 * 这不是渲染性能问题：同期 `dumpsys gfxinfo` 记录 Janky frames 仅 0.75%、
 * 帧时间 50th=10ms。因此改为「顶部信息固定 + 地图吃满剩余高度」，
 * 地图直接挂在 fillMaxSize 的 Column 下，没有任何 scrollable 祖先与它争手势。
 */
@Composable
fun TripDetailPage(
    trip: TripEntry,
    startName: String?,
    endName: String?,
    tiandituWebKey: String,
    showBack: Boolean,
    onBack: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(
            title = "行程轨迹",
            subtitle = buildString {
                append(trip.day)
                val s = trip.startTime?.let(::hhmm)
                val e = trip.endTime?.let(::hhmm)
                if (s != null && e != null) append(" · $s → $e")
            },
            showBack = showBack,
            onBack = onBack,
        )

        // ---- 起终点 / 距离 / 时长 ----
        // 固定不滚动：地图需要一块不会被手势争抢的区域，信息区越紧凑，
        // 留给地图的高度越多。
        SectionCard(title = "行程") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                PlaceLine(
                    color = QQ3Colors.Success,
                    label = "起点",
                    name = startName,
                    time = trip.startTime?.let(::hhmm),
                )
                PlaceLine(
                    color = QQ3Colors.Danger,
                    label = "终点",
                    name = endName,
                    time = trip.endTime?.let(::hhmm),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(QQ3Colors.SurfaceMuted),
                )
                Row(Modifier.fillMaxWidth()) {
                    Metric(
                        value = formatDistance(trip.mileageKm),
                        label = "行程距离",
                        modifier = Modifier.weight(1f),
                    )
                    Metric(
                        value = formatDuration(trip.durationMinutes),
                        label = "行程时长",
                        modifier = Modifier.weight(1f),
                    )
                    Metric(
                        value = "${trip.track.points.size}",
                        label = "轨迹点",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // ---- 轨迹地图 ----
        // weight(1f)：吃掉剩余高度，且**直接**挂在本 Column 下（无滚动祖先）。
        // 地图上的拖动/双指缩放因此完全归地图，页面不再分走手势。
        if (trip.hasTrack && tiandituWebKey.isNotBlank()) {
            SectionCard(
                title = "行程轨迹",
                modifier = Modifier.weight(1f),
                bleedContent = true,
            ) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    TripTrackMap(
                        tiandituKey = tiandituWebKey,
                        trackJson = trackJsonOf(trip.track),
                        modifier = Modifier.fillMaxSize(),
                        fallback = {
                            Box(
                                Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "地图加载中…",
                                    fontSize = QQ3Type.Label,
                                    color = QQ3Colors.InkSecondary,
                                )
                            }
                        },
                    )
                }
            }
        } else if (tiandituWebKey.isBlank()) {
            Text(
                "未配置地图密钥，无法显示轨迹",
                fontSize = QQ3Type.Label,
                color = QQ3Colors.InkSecondary,
            )
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                "该次行程没有可用的轨迹点",
                fontSize = QQ3Type.Label,
                color = QQ3Colors.InkSecondary,
            )
            Spacer(Modifier.weight(1f))
        }

        Spacer(Modifier.height(QQ3Spacing.sm))
    }
}

/** 起点/终点一行：色点 + 标签 + 地名 + 时刻。地名缺失时显示「—」而不是空白。 */
@Composable
private fun PlaceLine(
    color: androidx.compose.ui.graphics.Color,
    label: String,
    name: String?,
    time: String?,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.size(QQ3Spacing.sm))
        Text(
            label,
            fontSize = QQ3Type.Meta,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.size(width = 26.dp, height = 16.dp),
        )
        Text(
            name ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = QQ3Colors.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        time?.let {
            Spacer(Modifier.size(QQ3Spacing.sm))
            Text(it, fontSize = QQ3Type.Label, color = QQ3Colors.InkSecondary)
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = QQ3Type.BarTitle, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
    }
}
