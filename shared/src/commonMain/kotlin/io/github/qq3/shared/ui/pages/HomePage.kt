package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.GeoCoord
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.platform.rememberPhoneLocation
import io.github.qq3.shared.ui.components.CarTyreView
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.DEFAULT_CAR_IMAGE_ASPECT
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.SwitchStateRow
import io.github.qq3.shared.ui.components.TitleTone
import io.github.qq3.shared.ui.components.glassCardSurface
import io.github.qq3.shared.ui.components.hairlineBorder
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
 * 唯一操作入口是地图右上角的「导航到车」图标：点击调起系统地图选择器，
 * 其余功能仍通过底部导航直达。
 *
 * ## 一屏约束（2026-12-11 用户硬性要求）
 *
 * 不论放多少信息，首页不得超过一屏、不能出现滚动条。因此本页没有
 * `verticalScroll`，改为「固定高度区块 + 地图吃剩余」：
 *
 * | 区块 | 高度来源 |
 * | --- | --- |
 * | 顶栏（车名 + 驻车 / 状态） | 内容自适应 |
 * | 车图卡（车图 + 胎压 + 读数 + 开关状态） | 内容自适应 |
 * | 当前位置地图 | `weight(1f)` 吃掉剩余高度 |
 *
 * 实测 375dp 宽 / 816dp 高的屏：前两块约 360dp，地图能分到约 270dp。
 * 屏更矮时地图先被压缩；这是本页唯一会牺牲的区块，因为地图「看车在哪」
 * 对精度的要求远低于读数和胎压。
 *
 * ## 为什么加回「电量 / 续航 / 车锁」读数
 *
 * 这三个读数曾被移走（理由是控制页已有）。真机看过之后推翻：
 * 首页只剩「一张图 + 一个地图」，没有任何数字，用户每次都要切页才知道
 * 电量还够不够。现在它们作为车图卡底部的一行，不额外占一张卡的高度。
 *
 * ## 为什么并入开关状态（2026-12-12）
 *
 * 用户要求把状态页的数据并入首页。驻车状态回答「车现在停没停」，
 * 接在顶栏车名后面；开关状态则接在读数行
 * 下方——车图卡从此自上而下是「车长什么样 → 每个轮子 → 够不够用 →
 * 门窗空调是否妥当」，一张卡回答完「这辆车现在怎么样」。
 *
 * 开关状态行复用状态页留下的同一套文案与配色（见 [SwitchStateRow]），
 * 新增的约 72dp 全部由地图吸收，读数与开关状态不被压缩。
 *
 * 状态页本身已于 2026-12-12 删除：它的内容现在全在本页，单独一页只是重复。
 *
 * 数据时间**只在顶栏状态行**表达一次（2026-12-10 用户要求），
 * 卡内不再重复「N 分钟前」。
 */
@Composable
fun HomePage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    refreshing: Boolean,
    tiandituWebKey: String,
    onRefresh: () -> Unit,
    onNavigateToCar: () -> Unit,
) {
    // 快照坐标缺失（定位关闭/无效哨兵）或未配置天地图 key 时不显示地图。
    // 这种情况没有地图来吃剩余高度，由底部的 Spacer(weight(1f)) 兜底。
    val pointJson = if (snapshot.longitude != null && snapshot.latitude != null) {
        // 车况坐标是 GCJ02；天地图使用 WGS84/CGCS2000，在展示边界转换。
        val p = GeoCoord.gcj02ToWgs84(snapshot.longitude, snapshot.latitude)
        """{"lon":${p.lon},"lat":${p.lat}}"""
    } else null
    val showMap = pointJson != null && tiandituWebKey.isNotBlank()

    // 手机当前位置（WGS84）：只在爱车页可见、App 在前台时取。
    // 与车算距离时在 GeoCoord 里对齐坐标系（手机转 GCJ02，车况已是 GCJ02）。
    val phoneLocation = rememberPhoneLocation(active = showMap)
    // 手机定位是系统原生 WGS84，与天地图一致，不需要坐标转换。
    val myPointJson = phoneLocation?.let {
        """{"lon":${it.lon},"lat":${it.lat}}"""
    }
    val distanceMeters = GeoCoord.phoneToCarMeters(
        phoneLon = phoneLocation?.lon,
        phoneLat = phoneLocation?.lat,
        carLon = snapshot.longitude,
        carLat = snapshot.latitude,
    )

    // 车图改为内置资源（2026-12-11）：不再从服务端拉 carImageUrl。
    // 原因有二：① 官方图自带大片透明留白与灰底，显示层裁不掉（裁会伤车顶）；
    // ② 内置图随包发布、首帧即出，不依赖网络与解码失败降级。
    val carImage: ImageBitmap = imageResource(Res.drawable.car_qq3_side)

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
                // 首页内容固定一屏、不产生实际滚动；这里挂一个零消耗的
                // scrollable，只为了把下拉手势转成嵌套滚动事件交给
                // QQ3PullRefresh 处理（布局与高度分配保持原样）。
                .scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
                .padding(horizontal = QQ3Spacing.md),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
            Spacer(Modifier.height(QQ3Spacing.sm))

            // ---- 顶栏 ----
            HomeTopBar(
                vehicle = vehicle,
                snapshot = snapshot,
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

                Spacer(Modifier.height(QQ3Spacing.sm))

                // 开关状态行与读数行之间同样用发丝线分隔：两行都是并排格子，
                // 线上「够不够用」，线下「门窗空调是否妥当」。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(QQ3Colors.Hairline),
                )

                Spacer(Modifier.height(QQ3Spacing.sm))

                SwitchStateRow(snapshot = snapshot)
            }

            // ---- 当前位置小地图：吃掉剩余高度 ----
            if (showMap) {
                SectionCard(
                    title = "当前位置",
                    titleTone = TitleTone.Muted,
                    leadingIcon = IconKind.Location,
                    bleedContent = true,
                    modifier = Modifier.weight(1f),
                    // 距离放在标题行右侧，不另起一行：首页一屏约束下地图没有余量。
                    // 拿不到距离（未授权 / 还没定位）时什么都不显示，不占位。
                    trailing = distanceMeters?.let { meters ->
                        {
                            Text(
                                text = "距我 ${GeoCoord.formatDistance(meters)}",
                                fontSize = QQ3Type.Meta,
                                color = QQ3Colors.InkSecondary,
                                maxLines = 1,
                            )
                        }
                    },
                ) {
                    // 地图撑满卡片内容区，导航图标浮在地图右上角（「距我 X」正下方）。
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        VehicleLocationMap(
                            tiandituKey = tiandituWebKey,
                            pointJson = pointJson,
                            myPointJson = myPointJson,
                            modifier = Modifier.fillMaxSize(),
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
                        // 纯图标、无文字：36dp 圆角方块 + 白底 + 发丝描边，
                        // 与顶栏按钮同一套尺寸语言；浮在地图上必须有实底，
                        // 否则地图瓦片颜色会让图标时隐时现。
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(QQ3Spacing.sm)
                                .size(36.dp)
                                .clip(RoundedCornerShape(QQ3Shapes.Small))
                                .background(QQ3Colors.Surface)
                                .hairlineBorder(RoundedCornerShape(QQ3Shapes.Small))
                                .semantics { contentDescription = "导航到车" }
                                .clickable(onClickLabel = "导航到车", onClick = onNavigateToCar),
                            contentAlignment = Alignment.Center,
                        ) {
                            QQ3Icon(
                                IconKind.Navigate,
                                QQ3Colors.Accent,
                                size = 18.dp,
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * 顶栏：车名 + 驻车状态（圆点 + 文字）为第一行；「在线/离线 · 时间」为第二行。
 *
 * 与上一版的差异一：VIN 不再拼进状态行。原来一行是
 * 「离线 · 最后在线 12-11 14:24 · ****4447」，窄屏上会被省略号截断，
 * 而且 VIN 对「这辆车现在怎么样」没有信息量，只是占了半行。
 *
 * 差异二（2026-12-12）：驻车状态接在车名后面，来自并入的状态页数据。
 * 它原来在顶栏右侧，现移到这里——车名与「停没停」都是一眼要看的，
 * 放在同一行最顺。累计里程则移到了
 * 「我的」页的「当前车辆」卡：里程属于车辆档案，首页顶栏不放。
 *
 * 车名后面原有的在线圆点已去掉，圆点改给驻车状态：一行里只留一个圆点，
 * 两个圆点并排会分不清哪个是哪个。在不在线仍由第二行的文字表达
 * （「在线 · 时间」/「离线 · 最后在线 时间」）。
 *
 * 「行驶中」只表示「没在驻车」，不代表车正在动——车停着但没拉手刹
 * 也会显示行驶中。
 */
@Composable
private fun HomeTopBar(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 左侧文字列吃 weight(1f)：状态行可能较长，让列自己承担剩余宽度。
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
                    // 车名过长时先截车名、不挤掉驻车状态：车名最多占剩余宽度，
                    // 驻车状态用固定宽度（不参与压缩）。
                    modifier = Modifier.weight(1f, fill = false),
                )
                // 驻车状态：与车名同行，「圆点 + 文字」。圆点与文字同色：
                // 驻车中绿、行驶中橙、未知灰。文字用 Value 档（14sp），
                // 比 Meta 档大一档——11sp 时在 20sp 的车名旁边显得太小（真机看过）。
                // 「行驶中」表示「没在驻车」，不代表车正在动。
                val parked = snapshot.parking
                val parkColor = when (parked) {
                    true -> QQ3Colors.Success
                    false -> QQ3Colors.Warning
                    null -> QQ3Colors.InkSecondary
                }
                Spacer(Modifier.size(QQ3Spacing.sm))
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(parkColor),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = when (parked) {
                        true -> "驻车中"
                        false -> "行驶中"
                        null -> "驻车未知"
                    },
                    fontSize = QQ3Type.Value,
                    color = parkColor,
                    maxLines = 1,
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
    }
}

/**
 * 关键读数：电量 / 续航 / 车锁，三格等宽并排。
 *
 * 只放三个而不是四个（里程在「我的」页）：首页的职责是「一眼看车够不够用」，
 * 里程是保养/统计用的，属于车辆档案。三格在 375dp 宽下每格约 100dp，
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
            // 标签是「车锁」而不是「车门」：本格取的是 doorLocked（车况 doorLock，
            // 门锁状态），与下方开关状态行的「车门 已关/未关」（四门开关）是两回事。
            // 曾误写成「车门」，与开关状态行的车门重名。
            label = "车锁",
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
