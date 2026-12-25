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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.GeoCoord
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.platform.VehicleLocationMap
import io.github.qq3.shared.platform.rememberPhoneLocation
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.PrimaryActionButton
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.StatusPill
import io.github.qq3.shared.ui.components.SurfaceCard
import io.github.qq3.shared.ui.components.hairlineBorder
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 当前位置二级页：真实地图 + 地址/坐标 + 导航/寻车/刷新。
 *
 * 地图用 weight(1f) 吃掉剩余高度，且**不放进任何可滚动容器**：
 * WebView 的拖动/双指缩放不会被父级滚动吞掉。
 * 顶部栏与下方信息区各自放在独立的纵向滚动容器里，只用于把下拉手势
 * 冒泡给 PullToRefreshBox——在这两处下拉即可刷新，地图区域保持原生手势。
 *
 * 爱车首页只放紧凑卡（不加载真实地图），点击后进入本页。
 */
@Composable
fun LocationPage(
    snapshot: VehicleSnapshot,
    address: String?,
    addressLoading: Boolean,
    tiandituWebKey: String,
    refreshing: Boolean,
    busy: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onNavigateToCar: () -> Unit,
    onFindCar: () -> Unit,
    onOpenMapSettings: () -> Unit,
) {
    val pointJson = if (snapshot.longitude != null && snapshot.latitude != null) {
        // 车况坐标是 GCJ02；天地图使用 WGS84/CGCS2000，在展示边界转换。
        val p = GeoCoord.gcj02ToWgs84(snapshot.longitude, snapshot.latitude)
        """{"lon":${p.lon},"lat":${p.lat}}"""
    } else null
    val showMap = pointJson != null && tiandituWebKey.isNotBlank()
    val phoneLocation = rememberPhoneLocation(
        active = snapshot.longitude != null && snapshot.latitude != null,
    )
    val myPointJson = phoneLocation?.let { """{"lon":${it.lon},"lat":${it.lat}}""" }
    val distanceMeters = GeoCoord.phoneToCarMeters(
        phoneLon = phoneLocation?.lon,
        phoneLat = phoneLocation?.lat,
        carLon = snapshot.longitude,
        carLat = snapshot.latitude,
    )
    val statusText = when (snapshot.online) {
        true -> "车辆在线"
        false -> "车辆离线"
        null -> "车辆状态未知"
    }
    val statusColor = when (snapshot.online) {
        true -> QQ3Colors.Success
        false -> QQ3Colors.InkSecondary
        null -> QQ3Colors.InkSecondary
    }
    val coordsText = if (snapshot.latitude != null && snapshot.longitude != null) {
        "${GeoCoord.formatCoord(snapshot.latitude)}, ${GeoCoord.formatCoord(snapshot.longitude)}"
    } else {
        "坐标未知"
    }
    val addressText = when {
        address != null -> address
        addressLoading -> "正在解析位置…"
        snapshot.latitude != null && snapshot.longitude != null -> coordsText
        else -> "车辆暂未定位"
    }

    QQ3PullRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = QQ3Spacing.md),
        ) {
            // 顶部栏放在独立的纵向滚动容器里，只为让下拉手势能冒泡到
            // PullToRefreshBox；它本身内容很短，不会产生实际滚动。
            // 地图不在任何可滚动容器内，避免父级滚动抢走 WebView 手势。
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                PageTopBar(
                    title = "当前位置",
                    subtitle = "车辆定位与地图",
                    onBack = onBack,
                    showBack = false,
                )
            }

        // ---- 真实地图：非滚动 Column + weight(1f)，保证 WebView 手势 ----
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(QQ3Shapes.Card))
                .hairlineBorder(RoundedCornerShape(QQ3Shapes.Card)),
        ) {
            if (showMap) {
                VehicleLocationMap(
                    tiandituKey = tiandituWebKey,
                    pointJson = pointJson.orEmpty(),
                    myPointJson = myPointJson,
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
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(QQ3Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    QQ3Icon(IconKind.Location, QQ3Colors.InkSecondary, size = 36.dp)
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    Text(
                        if (tiandituWebKey.isBlank()) "未配置地图密钥" else "车辆暂未定位",
                        fontSize = QQ3Type.Value,
                        fontWeight = FontWeight.SemiBold,
                        color = QQ3Colors.Ink,
                    )
                    Spacer(Modifier.height(QQ3Spacing.xs))
                    Text(
                        if (tiandituWebKey.isBlank()) {
                            "请在「我的 → 地图」填写浏览器端与 Android 平台 Key"
                        } else {
                            "等待车辆上报有效坐标后再显示地图"
                        },
                        fontSize = QQ3Type.Label,
                        color = QQ3Colors.InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                    if (tiandituWebKey.isBlank()) {
                        Spacer(Modifier.height(QQ3Spacing.md))
                        Box(Modifier.fillMaxWidth(0.7f)) {
                            PrimaryActionButton(
                                text = "去配置地图密钥",
                                onClick = onOpenMapSettings,
                            )
                        }
                    }
                }
            }
        }

        // 下方信息区同样放在独立滚动容器里：内容放不下时可滚动，
        // 在顶部继续下拉则触发整页刷新。
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
        Spacer(Modifier.height(QQ3Spacing.md))

        // ---- 位置信息 ----
        SurfaceCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(text = statusText, color = statusColor)
                Spacer(Modifier.weight(1f))
                snapshot.lastSeenAbsolute()?.let {
                    Text(
                        "更新于 $it",
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(QQ3Spacing.sm))
            Text(
                addressText,
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = QQ3Colors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(QQ3Spacing.xs))
            Text(
                "坐标 $coordsText",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
            )
            if (distanceMeters != null) {
                Spacer(Modifier.height(QQ3Spacing.xs))
                Text(
                    "距我 ${GeoCoord.formatDistance(distanceMeters)}",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        Spacer(Modifier.height(QQ3Spacing.md))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            PrimaryActionButton(
                text = "导航到车",
                onClick = onNavigateToCar,
                modifier = Modifier.weight(1f),
            )
            PrimaryActionButton(
                text = "闪灯鸣笛",
                onClick = onFindCar,
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            PrimaryActionButton(
                text = "刷新定位",
                onClick = onRefresh,
                enabled = !refreshing,
                containerColor = QQ3Colors.SurfaceMuted,
                contentColor = QQ3Colors.Ink,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(QQ3Spacing.xs))
        Text(
            "闪灯鸣笛需要控制密码；坐标与位置仅在本机使用。",
            fontSize = QQ3Type.Micro,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.height(QQ3Spacing.md))
        }
        }
    }
}
