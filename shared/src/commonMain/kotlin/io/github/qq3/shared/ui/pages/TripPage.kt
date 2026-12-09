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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.TripDetail
import io.github.qq3.shared.TripSettings
import io.github.qq3.shared.TripSummary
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
 * 行驶记录页。
 *
 * 展示最近一次行程摘要与详情、有记录的日期列表。
 * 不画轨迹地图（按需求：不做轨迹）——只标明轨迹点数量。
 */
@Composable
fun TripPage(
    settings: TripSettings?,
    last: TripSummary?,
    detail: TripDetail?,
    dates: List<String>,
    loading: Boolean,
    message: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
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

        if (loading) {
            Row(
                Modifier.fillMaxWidth().height(120.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = QQ3Colors.QQBlue)
            }
        }

        // ---- 最近一次行程 ----
        SectionTitle("最近一次行程")
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .background(QQ3Colors.Card)
                .padding(QQ3Spacing.md),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
            Row(Modifier.fillMaxWidth()) {
                BigMetric(
                    value = formatDistance(detail?.distanceKm ?: last?.distanceKm),
                    label = "行驶距离",
                    modifier = Modifier.weight(1f),
                )
                BigMetric(
                    value = formatDuration(detail?.durationMinutes ?: last?.durationMinutes),
                    label = "行驶时长",
                    modifier = Modifier.weight(1f),
                )
            }

            if (detail != null && detail.hasTrack) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QQ3Icon(IconKind.Location, QQ3Colors.InkSecondary, size = 14.dp)
                    Spacer(Modifier.size(5.dp))
                    Text(
                        "含轨迹 ${detail.trackPointCount} 个点",
                        fontSize = 11.sp,
                        color = QQ3Colors.InkSecondary,
                    )
                }
            }
        }

        // ---- 记录开关 ----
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

        // ---- 有记录的日期 ----
        SectionTitle("记录日期")
        if (dates.isEmpty()) {
            Text(
                "暂无行程记录",
                fontSize = 12.sp,
                color = QQ3Colors.InkSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(QQ3Shapes.Card))
                    .background(QQ3Colors.Card)
                    .padding(QQ3Spacing.md),
                verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            ) {
                dates.forEach { date ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QQ3Icon(IconKind.Car, QQ3Colors.InkSecondary, size = 14.dp)
                        Spacer(Modifier.size(QQ3Spacing.sm))
                        Text(date, fontSize = 13.sp, color = QQ3Colors.Ink)
                    }
                }
            }
        }

        message?.let {
            Text(it, fontSize = 12.sp, color = QQ3Colors.QQBlueDark, modifier = Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}

@Composable
private fun BigMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = QQ3Colors.Ink)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = QQ3Colors.InkSecondary)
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
