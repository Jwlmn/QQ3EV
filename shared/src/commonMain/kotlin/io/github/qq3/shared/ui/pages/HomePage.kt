package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.CarTyreView
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.DEFAULT_CAR_IMAGE_ASPECT
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.TitleTone
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type
import io.github.qq3.shared.platform.VehicleLocationMap
import chery_qq3.shared.generated.resources.Res
import chery_qq3.shared.generated.resources.car_qq3_side
import org.jetbrains.compose.resources.imageResource

/**
 * 爱车（首页）：纯展示，**不滚动，一屏放完**。
 *
 * 不承载任何操作入口——所有功能通过底部导航直达。
 *
 * ## 一屏约束（2026-12-11 用户硬性要求）
 *
 * 不论放多少信息，首页不得超过一屏、不能出现滚动条。因此本页没有
 * `verticalScroll`，改为「固定高度区块 + 地图吃剩余」：
 *
 * | 区块 | 高度来源 |
 * | --- | --- |
 * | 顶栏（车名 + 状态） | 内容自适应 |
 * | 车图卡（车图 + 读数 + 胎压） | 内容自适应 |
 * | 当前位置地图 | `weight(1f)` 吃掉剩余高度 |
 *
 * 实测 375dp 宽 / 816dp 高的屏：前两块约 360dp，地图能分到约 270dp。
 * 屏更矮时地图先被压缩；这是本页唯一会牺牲的区块，因为地图「看车在哪」
 * 对精度的要求远低于读数和胎压。
 *
 * ## 为什么加回「电量 / 续航 / 车锁」读数
 *
 * 这三个读数曾被移走（理由是控制页与状态页已有）。真机看过之后推翻：
 * 首页只剩「一张图 + 一个地图」，没有任何数字，用户每次都要切页才知道
 * 电量还够不够。现在它们作为车图卡底部的一行，不额外占一张卡的高度。
 *
 * 数据时间**只在顶栏状态行**表达一次（2026-12-10 用户要求），
 * 卡内不再重复「N 分钟前」。
 */
@Composable
fun HomePage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    loading: Boolean,
    amapKey: String,
    amapSecurityJsCode: String,
    onRefresh: () -> Unit,
) {
    // 快照坐标缺失（定位关闭/无效哨兵）或未配置高德 key 时不显示地图。
    // 这种情况没有地图来吃剩余高度，由底部的 Spacer(weight(1f)) 兜底。
    val pointJson = if (snapshot.longitude != null && snapshot.latitude != null) {
        """{"lon":${snapshot.longitude},"lat":${snapshot.latitude}}"""
    } else null
    val showMap = pointJson != null && amapKey.isNotBlank()

    // 车图改为内置资源（2026-12-11）：不再从服务端拉 carImageUrl。
    // 原因有二：① 官方图自带大片透明留白与灰底，显示层裁不掉（裁会伤车顶）；
    // ② 内置图随包发布、首帧即出，不依赖网络与解码失败降级。
    val carImage: ImageBitmap = imageResource(Res.drawable.car_qq3_side)

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 顶栏 ----
        HomeTopBar(
            vehicle = vehicle,
            snapshot = snapshot,
            loading = loading,
            onRefresh = onRefresh,
        )

        // ---- 车图 + 读数 + 四轮胎压（一张卡）----
        Column(
            Modifier
                .fillMaxWidth()
                .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
                .padding(QQ3Spacing.md),
        ) {
            CarTyreView(
                carImage = carImage,
                tyreAlarms = snapshot.tyreAlarms,
                imageAspectRatio = DEFAULT_CAR_IMAGE_ASPECT,
            )

            Spacer(Modifier.height(QQ3Spacing.sm))

            // 读数行与胎压行之间用一条发丝线分隔：两行都是「四个并排的格子」，
            // 没有线的话分不清哪一行是读数、哪一行是胎压。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(QQ3Colors.Hairline),
            )

            Spacer(Modifier.height(QQ3Spacing.sm))

            KeyMetrics(snapshot = snapshot)
        }

        // ---- 当前位置小地图：吃掉剩余高度 ----
        if (showMap) {
            SectionCard(
                title = "当前位置",
                titleTone = TitleTone.Muted,
                leadingIcon = IconKind.Location,
                bleedContent = true,
                modifier = Modifier.weight(1f),
            ) {
                VehicleLocationMap(
                    amapKey = amapKey,
                    securityJsCode = amapSecurityJsCode,
                    pointJson = pointJson!!,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    fallback = {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(),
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
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * 顶栏：车名 + 在线圆点为第一行；「在线/离线 · 时间」为第二行；刷新靠右。
 *
 * 与上一版的差异：VIN 不再拼进状态行。原来一行是
 * 「离线 · 最后在线 12-11 14:24 · ****4447」，窄屏上会被省略号截断，
 * 而且 VIN 对「这辆车现在怎么样」没有信息量，只是占了半行。
 */
@Composable
private fun HomeTopBar(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    loading: Boolean,
    onRefresh: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 左侧文字列吃 weight(1f)：状态行可能较长，让列自己承担剩余宽度，
        // 刷新按钮就永远压不到、也挪不了位。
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
            // dataTime 是车辆最后一次上报的时刻：在线时它就是「现在这份读数的时间」，
            // 离线时它停在最后一次上报，等价于「最后在线」。
            // 直接给绝对时间，不做「N 分钟前」换算——用户明确要求。
            val abs = snapshot.lastSeenAbsolute()
            val statusLine = when (snapshot.online) {
                true -> if (abs != null) "在线 · $abs" else "在线"
                false -> if (abs != null) "离线 · 最后在线 $abs" else "离线"
                null -> if (abs != null) "最后上报 $abs" else "状态未知"
            }
            Text(
                text = statusLine,
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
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
}

/**
 * 关键读数：电量 / 续航 / 车锁，三格等宽并排。
 *
 * 只放三个而不是四个（里程不进首页）：首页的职责是「一眼看车够不够用」，
 * 里程是保养/统计用的，状态页已有。三格在 375dp 宽下每格约 100dp，
 * 数值 + 单位不会折行。
 */
@Composable
private fun KeyMetrics(snapshot: VehicleSnapshot) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        MetricCell(
            value = snapshot.batteryPercent?.toString() ?: "—",
            unit = if (snapshot.batteryPercent != null) "%" else "",
            label = "电量",
            valueColor = homeBatteryColor(snapshot.batteryPercent),
            modifier = Modifier.weight(1f),
        )
        MetricCell(
            value = snapshot.rangeKm?.toString() ?: "—",
            unit = if (snapshot.rangeKm != null) "km" else "",
            label = "续航",
            modifier = Modifier.weight(1f),
        )
        MetricCell(
            value = when (snapshot.doorLocked) {
                true -> "已锁"
                false -> "未锁"
                null -> "—"
            },
            unit = "",
            label = "车门",
            valueColor = when (snapshot.doorLocked) {
                true -> QQ3Colors.Success
                false -> QQ3Colors.Warning
                null -> QQ3Colors.InkSecondary
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 读数格：数值大、单位小、标签在下，居中排布。
 *
 * 容器（56dp 高 / Button 圆角 / 浅灰底）与同一张卡里的胎压格完全一致，
 * 两行并排格子用同一种容器语言，页面才不会一半是线框一半是色块。
 */
@Composable
private fun MetricCell(
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = QQ3Colors.Ink,
) {
    Column(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(QQ3Colors.SurfaceMuted),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontSize = QQ3Type.BarTitle,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    fontSize = QQ3Type.Meta,
                    color = valueColor,
                    modifier = Modifier.padding(start = 1.dp, bottom = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(1.dp))
        Text(label, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary, maxLines = 1)
    }
}

/** 电量颜色：>50% 绿、>20% 橙、其余红；未知为灰。与 HeroCard 保持一致。 */
private fun homeBatteryColor(percent: Int?): Color = when {
    percent == null -> QQ3Colors.InkSecondary
    percent > 50 -> QQ3Colors.BatteryHigh
    percent > 20 -> QQ3Colors.BatteryMid
    else -> QQ3Colors.BatteryLow
}
