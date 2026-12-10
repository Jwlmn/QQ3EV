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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.CarTyreView
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.platform.VehicleLocationMap

/**
 * 爱车（首页）：纯展示。
 *
 * 不承载任何操作入口——所有功能通过底部导航直达。
 * 内容：车图 + 四轮胎压状态 + 当前位置小地图。
 *
 * 电量 / 续航 / 车锁的概括板块已移除：电量与续航在「电量管理」页有更完整的
 * 呈现（含 CLTC、电池温度、充电状态），车锁在「控制」页的锁车按钮上直接可见。
 * 首页只保留"一眼看车"的信息，不重复罗列数字。
 */
@Composable
fun HomePage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    carImageBytes: ByteArray?,
    loading: Boolean,
    nowMillis: Long,
    amapKey: String,
    amapSecurityJsCode: String,
    onRefresh: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 顶栏 ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        // name 是用户在官方 App 里给车取的名字，优先展示
                        vehicle.name ?: vehicle.model ?: "我的 QQ3",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = QQ3Colors.Ink,
                    )
                    Spacer(Modifier.size(6.dp))
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (snapshot.online == true) QQ3Colors.Success
                                else QQ3Colors.Neutral
                            ),
                    )
                }
                // 离线时显示最后在线时刻——dataTime 停在最后一次上报时间，
                // 正好等价于车辆最后在线的时间。在线时不显示（就是现在）。
                // 直接给绝对时间，不做「N 分钟前」换算——用户明确要求。
                val statusLine = when (snapshot.online) {
                    true -> "在线 · ${vehicle.maskedVin}"
                    false -> {
                        val abs = snapshot.lastSeenAbsolute()
                        if (abs != null) "离线 · 最后在线 $abs" else "离线 · ${vehicle.maskedVin}"
                    }
                    null -> vehicle.maskedVin
                }
                Text(
                    text = statusLine,
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRefresh, enabled = !loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QQ3Icon(
                        IconKind.Refresh,
                        if (loading) QQ3Colors.InkSecondary else QQ3Colors.Accent,
                        size = 16.dp,
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        if (loading) "刷新中" else "刷新",
                        fontSize = 13.sp,
                        color = if (loading) QQ3Colors.InkSecondary else QQ3Colors.Accent,
                    )
                }
            }
        }

        // ---- 车图 + 四轮胎压 ----
        Box(
            Modifier
                .fillMaxWidth()
                .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
                .padding(QQ3Spacing.md),
        ) {
            CarTyreView(
                carImageBytes = carImageBytes,
                tyreAlarms = snapshot.tyreAlarms,
            )
        }

        // ---- 当前位置小地图 ----
        // 快照坐标缺失（定位关闭/无效哨兵）或未配置高德 key 时整卡不显示。
        val pointJson = if (snapshot.longitude != null && snapshot.latitude != null) {
            """{"lon":${snapshot.longitude},"lat":${snapshot.latitude}}"""
        } else null
        if (pointJson != null && amapKey.isNotBlank()) {
            // bleedContent：地图贴住卡片左右边缘，标题与下方定位时间各自带内边距
            SectionCard(title = "当前位置", bleedContent = true) {
                VehicleLocationMap(
                    amapKey = amapKey,
                    securityJsCode = amapSecurityJsCode,
                    pointJson = pointJson,
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    fallback = {
                        Box(
                            Modifier.fillMaxWidth().height(200.dp),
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
                // 定位时间 = 车辆最后上报时间（车不动坐标就不动）
                // 收进卡内：它描述的是这张地图的数据来源，放在卡外会被误读成页面级信息
                snapshot.lastSeenAbsolute()?.let {
                    Text(
                        "定位时间 $it · ${if (snapshot.online == true) "实时" else "最后上报"}",
                        fontSize = 10.sp,
                        color = QQ3Colors.InkSecondary,
                        modifier = Modifier.fillMaxWidth().padding(
                            start = QQ3Spacing.md,
                            end = QQ3Spacing.md,
                            top = QQ3Spacing.sm,
                            // 底部多给 4dp：贴边内容没有卡片内边距兜底，
                            // 太少会让最后一行字贴着圆角
                            bottom = QQ3Spacing.md,
                        ),
                    )
                }
            }
        }

        // ---- 数据时效 ----
        val age = if (nowMillis > 0) snapshot.minutesSinceUpdate(nowMillis) else null
        if (age != null && age >= 30) {
            Text(
                text = "数据 $age 分钟前",
                fontSize = 10.sp,
                color = QQ3Colors.InkSecondary.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
        // 尾部不留白，理由同 ControlPage：内容止于导航栏上方，导航栏自带分隔线。
    }
}
