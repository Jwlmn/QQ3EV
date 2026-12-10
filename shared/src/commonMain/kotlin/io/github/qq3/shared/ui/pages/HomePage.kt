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
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.qq3.shared.ui.theme.QQ3Type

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
            // 左侧文字列吃 weight(1f)：状态行里加了时间后可能很长，
            // 让列自己承担剩余宽度，刷新按钮就永远压不到、也挪不了位。
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        // name 是用户在官方 App 里给车取的名字，优先展示
                        vehicle.name ?: vehicle.model ?: "我的 QQ3",
                        fontSize = QQ3Type.PageTitle,
                        fontWeight = FontWeight.Bold,
                        color = QQ3Colors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                // 数据时间**只在这一处**表达（2026-12-10 用户要求）：
                // 原来地图卡下方还有一行「定位时间」、页面底部还有一行「数据 N 分钟前」，
                // 三处取的都是 dataTime，重复且把页面撑出了滚动条。
                //
                // dataTime 是车辆最后一次上报的时刻：在线时它就是「现在这份读数的时间」，
                // 离线时它停在最后一次上报，等价于「最后在线」。
                // 直接给绝对时间，不做「N 分钟前」换算——用户明确要求。
                val abs = snapshot.lastSeenAbsolute()
                val statusLine = when (snapshot.online) {
                    true -> if (abs != null) "在线 · $abs · ${vehicle.maskedVin}"
                    else "在线 · ${vehicle.maskedVin}"
                    false -> if (abs != null) "离线 · 最后在线 $abs · ${vehicle.maskedVin}"
                    else "离线 · ${vehicle.maskedVin}"
                    null -> vehicle.maskedVin
                }
                Text(
                    text = statusLine,
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                    // 实测最长的组合是「离线 · 最后在线 MM-dd HH:mm · ****4447」，
                    // 窄屏上会顶到刷新按钮，这里宁可省略也不折行——
                    // 折行会把顶栏撑高，下方地图卡就会被挤出屏幕。
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
                        fontSize = QQ3Type.Value,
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
            // bleedContent：地图贴住卡片左右与下边缘，标题保留内边距。
            //
            // 定位时间原先放在地图下方，2026-12-10 已并入顶栏状态行——
            // 两处取的是同一个 dataTime，没必要在页面里说两遍；
            // 去掉后这张卡只剩地图，「看车在哪」这件事也更干净。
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
                                fontSize = QQ3Type.Label,
                                color = QQ3Colors.InkSecondary,
                            )
                        }
                    },
                )
            }
        }

        // 尾部不留白，理由同 ControlPage：内容止于导航栏上方，导航栏自带分隔线。
    }
}
