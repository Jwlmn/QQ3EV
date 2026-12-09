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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import io.github.qq3.shared.TripTrack
import io.github.qq3.shared.formatDistance
import io.github.qq3.shared.formatDuration
import io.github.qq3.shared.hhmm
import io.github.qq3.shared.platform.TripTrackMap
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 轨迹点序列化为 renderTrack 期望的 [{lon,lat},...] JSON 数组字符串。 */
private fun trackJsonOf(track: TripTrack): String = track.points.joinToString(
    prefix = "[",
    postfix = "]",
    separator = ",",
) { p -> """{"lon":${p.lon},"lat":${p.lat}}""" }

/**
 * 单次行程的轨迹详情页（从行驶记录列表点击进入）。
 *
 * 展示：起止时刻 + 起终点地名 + 距离/时长 + 轨迹地图。
 * 地图由平台 actual（TripTrackMap）内嵌 WebView 渲染高德 JS API。
 */
@Composable
fun TripDetailPage(
    trip: TripEntry,
    startName: String?,
    endName: String?,
    amapKey: String,
    amapSecurityJsCode: String,
    showBack: Boolean,
    onBack: () -> Unit,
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

        // ---- 起终点 ----
        SectionTitle("行程")
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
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
                    .background(QQ3Colors.CreamSoft),
            )
            Row(Modifier.fillMaxWidth()) {
                Metric(
                    value = formatDistance(trip.mileageKm),
                    label = "行驶距离",
                    modifier = Modifier.weight(1f),
                )
                Metric(
                    value = formatDuration(trip.durationMinutes),
                    label = "行驶时长",
                    modifier = Modifier.weight(1f),
                )
                Metric(
                    value = "${trip.track.points.size}",
                    label = "轨迹点",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ---- 轨迹地图 ----
        if (trip.hasTrack && amapKey.isNotBlank()) {
            SectionTitle("行驶轨迹")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(QQ3Shapes.Card))
                    .background(QQ3Colors.Card),
            ) {
                TripTrackMap(
                    amapKey = amapKey,
                    securityJsCode = amapSecurityJsCode,
                    trackJson = trackJsonOf(trip.track),
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    fallback = {
                        Box(
                            Modifier.fillMaxWidth().height(320.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "地图加载中…",
                                fontSize = 12.sp,
                                color = QQ3Colors.InkSecondary,
                            )
                        }
                    },
                )
            }
        } else if (amapKey.isBlank()) {
            Text(
                "未配置地图密钥，无法显示轨迹",
                fontSize = 12.sp,
                color = QQ3Colors.InkSecondary,
            )
        } else {
            Text(
                "该次行程没有可用的轨迹点",
                fontSize = 12.sp,
                color = QQ3Colors.InkSecondary,
            )
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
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
            fontSize = 11.sp,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.size(width = 26.dp, height = 16.dp),
        )
        Text(
            name ?: "—",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = QQ3Colors.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        time?.let {
            Spacer(Modifier.size(QQ3Spacing.sm))
            Text(it, fontSize = 12.sp, color = QQ3Colors.InkSecondary)
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = QQ3Colors.InkSecondary)
    }
}
