package io.github.qq3.shared.ui.pages

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.components.ChargingSummaryCard
import io.github.qq3.shared.ui.components.DEFAULT_CAR_IMAGE_ASPECT
import io.github.qq3.shared.ui.components.HeroGradient
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.QuickActionTile
import io.github.qq3.shared.ui.components.StatusPill
import io.github.qq3.shared.ui.components.SurfaceCard
import io.github.qq3.shared.ui.components.TrunkPickerDialog
import io.github.qq3.shared.ui.components.TyreAlarmRow
import io.github.qq3.shared.ui.components.VehicleLocationCard
import io.github.qq3.shared.ui.components.WindowPickerDialog
import io.github.qq3.shared.ui.components.batteryColor
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type
import chery_qq3.shared.generated.resources.Res
import chery_qq3.shared.generated.resources.car_qq3_front34
import org.jetbrains.compose.resources.imageResource

/**
 * 爱车首页（2026-12-25 UI 重构）。
 *
 * 布局语言参考社区截图：顶部车图 Hero + 玻璃卡片 + 大号读数 + 四宫格快捷
 * 操作 + 可滚动页面。页面允许超过一屏，不再沿用旧的「首页一屏」约束。
 *
 * 只展示 QQ3 实车验证过的能力（前/后备箱为 2026-12-25 新增的未实机验证例外，
 * 弹窗内已明确提示）：
 * - 充电与续航（电量 / 续航 / CLTC / 充电状态 / 电压 / 电流 / 功率）；
 * - 车锁、车窗三档、前/后备箱（合并入口）、寻车；
 * - 空调开关 + 设定温度（模式/风量车端没有，不显示）；
 * - 四轮胎压告警（只有告警标志，没有数值/胎温）；
 * - 当前位置紧凑卡（点击进入地图二级页）与行程入口。
 *
 * 车锁/车窗/前/后备箱的二次确认由 App 层统一弹窗（[onRequestAction]），车窗档位
 * 与前/后备箱选择在本页先弹窗，再交给 App 层确认。寻车需要控制密码，走 [onFindCar]。
 * 预约充电只保留在充电与续航二级页，首页不再放磁贴。
 */
@Composable
fun HomePage(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    refreshing: Boolean,
    busy: Boolean,
    /** 车辆位置地址（天地图完整地址）；null 时卡片回退显示坐标。 */
    address: String?,
    addressLoading: Boolean,
    /** 空调显示温度：App 层已按「待确认意图 > 车端最后已知值」解析好。 */
    airTemperature: Int,
    airOn: Boolean?,
    justCommandedAirOn: Boolean,
    pendingDoorLocked: Boolean?,
    pendingWindowMode: WindowMode?,
    onRefresh: () -> Unit,
    onRequestAction: (ControlAction) -> Unit,
    onFindCar: () -> Unit,
    onOpenClimate: () -> Unit,
    onOpenCharging: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenTrip: () -> Unit,
) {
    val carImage: ImageBitmap = imageResource(Res.drawable.car_qq3_front34)

    var showWindowPicker by remember { mutableStateOf(false) }
    var showTrunkPicker by remember { mutableStateOf(false) }
    val windowMode = pendingWindowMode ?: snapshot.windowMode
    val doorLocked = pendingDoorLocked ?: snapshot.doorLocked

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
                .verticalScroll(rememberScrollState())
                .padding(bottom = QQ3Spacing.lg),
        ) {
            // ---- Hero：渐变 + 顶栏（含锁状态）+ 车图 ----
            HeroGradient {
                Column(Modifier.fillMaxWidth().padding(horizontal = QQ3Spacing.md)) {
                    Spacer(Modifier.height(QQ3Spacing.sm))
                    HomeTopBar(
                        vehicle = vehicle,
                        snapshot = snapshot,
                        doorLocked = doorLocked,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(196.dp),
                    ) {
                        Image(
                            bitmap = carImage,
                            contentDescription = "车辆外观",
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .aspectRatio(DEFAULT_CAR_IMAGE_ASPECT)
                                .offset(y = (-8).dp)
                                .align(Alignment.BottomCenter),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = QQ3Spacing.md),
                verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
            ) {
                // ---- 充电与续航摘要（电量、续航、CLTC 与充电读数合并）----
                ChargingSummaryCard(snapshot = snapshot, onClick = onOpenCharging)

                // ---- 四宫格快捷操作 ----
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
                ) {
                    // 磁贴显示的是「点它会做什么」：已上锁 → 解锁；未锁/未知 → 上锁。
                    // 下方状态行仍显示车端当前状态，避免把动作误读成现状。
                    val lockTileLabel = if (doorLocked == true) "解锁" else "上锁"
                    QuickActionTile(
                        icon = if (doorLocked == true) IconKind.Unlock else IconKind.Lock,
                        label = lockTileLabel,
                        stateText = when (doorLocked) {
                            true -> "已上锁"
                            false -> "已解锁"
                            null -> "状态未知"
                        },
                        enabled = !busy,
                        onClick = {
                            onRequestAction(
                                if (doorLocked == true) ControlAction.UNLOCK else ControlAction.LOCK
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        icon = when (windowMode) {
                            WindowMode.Vent -> IconKind.Vent
                            WindowMode.Open -> IconKind.WindowOpen
                            else -> IconKind.Window
                        },
                        label = "车窗",
                        stateText = when (windowMode) {
                            WindowMode.Closed -> "已关闭"
                            WindowMode.Vent -> "留缝中"
                            WindowMode.Open -> "已打开"
                            WindowMode.Transition -> "切换中"
                            WindowMode.Unknown -> "状态未知"
                        },
                        enabled = !busy,
                        onClick = { showWindowPicker = true },
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        icon = IconKind.Trunk,
                        label = "前/后备箱",
                        stateText = "选择控制",
                        enabled = !busy,
                        onClick = { showTrunkPicker = true },
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        icon = IconKind.Horn,
                        label = "寻车",
                        stateText = "需要密码",
                        enabled = !busy,
                        onClick = onFindCar,
                        modifier = Modifier.weight(1f),
                    )
                }

                // ---- 座舱环境 ∥ 当前位置 ----
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
                ) {
                    ClimateSummaryCard(
                        airOn = airOn,
                        temperature = airTemperature,
                        justCommandedOn = justCommandedAirOn,
                        parking = snapshot.parking,
                        onClick = onOpenClimate,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    VehicleLocationCard(
                        snapshot = snapshot,
                        address = address,
                        addressLoading = addressLoading,
                        onClick = onOpenLocation,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }

                // ---- 胎压监测 ----
                TyreSummaryCard(snapshot = snapshot)

                // ---- 行程入口 ----
                TripEntryCard(onClick = onOpenTrip)
            }
        }
    }

    if (showWindowPicker) {
        WindowPickerDialog(
            windowMode = windowMode,
            busy = busy,
            onPick = { action ->
                showWindowPicker = false
                onRequestAction(action)
            },
            onDismiss = { showWindowPicker = false },
        )
    }

    if (showTrunkPicker) {
        TrunkPickerDialog(
            hoodClosed = snapshot.hoodClosed,
            busy = busy,
            onPick = { action ->
                showTrunkPicker = false
                onRequestAction(action)
            },
            onDismiss = { showTrunkPicker = false },
        )
    }
}

/**
 * 顶栏：车名 + 在线胶囊 + 最近更新时间，右侧为车锁状态胶囊。
 *
 * 车锁状态按参考图放在标题区域右侧；车型名不再单独显示在车图上。
 * 刷新统一走整页下拉，不再在顶栏放刷新按钮。
 */
@Composable
private fun HomeTopBar(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    doorLocked: Boolean?,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    vehicle.name ?: vehicle.model ?: "我的 QQ3",
                    fontSize = QQ3Type.PageTitle,
                    fontWeight = FontWeight.Bold,
                    color = QQ3Colors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(QQ3Spacing.sm))
                val online = snapshot.online
                StatusPill(
                    text = when (online) {
                        true -> "在线"
                        false -> "离线"
                        null -> "状态未知"
                    },
                    color = when (online) {
                        true -> QQ3Colors.Success
                        false -> QQ3Colors.InkSecondary
                        null -> QQ3Colors.InkSecondary
                    },
                )
            }
            Spacer(Modifier.height(2.dp))
            val abs = snapshot.lastSeenAbsolute()
            val parkingText = when (snapshot.parking) {
                true -> "驻车中"
                false -> "行驶中"
                null -> "驻车未知"
            }
            val updateText = abs?.let { "最近更新 $it" } ?: "更新时间未知"
            Text(
                "$parkingText · $updateText",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(QQ3Spacing.sm))
        val lockText = when (doorLocked) {
            true -> "已上锁"
            false -> "未上锁"
            null -> "锁状态未知"
        }
        val lockColor = when (doorLocked) {
            true -> QQ3Colors.Success
            false -> QQ3Colors.Warning
            null -> QQ3Colors.InkSecondary
        }
        StatusPill(
            text = lockText,
            color = lockColor,
            icon = if (doorLocked == false) IconKind.Unlock else IconKind.Lock,
        )
    }
}

/** 座舱环境摘要：目标温度 + 空调状态 + 驻车状态。 */
@Composable
private fun ClimateSummaryCard(
    airOn: Boolean?,
    temperature: Int,
    justCommandedOn: Boolean,
    parking: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val on = airOn == true
    val pending = justCommandedOn && !on
    val stateText = when {
        on -> "空调已开启"
        pending -> "已下发，待上报"
        else -> "空调已关闭"
    }
    val parkingText = when (parking) {
        true -> "驻车中"
        false -> "行驶中"
        null -> "驻车未知"
    }
    SurfaceCard(
        modifier = modifier.clickable(onClickLabel = "打开空调", onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "座舱环境",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(QQ3Colors.AccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                if (on) {
                    // 空调运行中：风扇匀速转动，表示正在工作
                    val transition = rememberInfiniteTransition(label = "climateFan")
                    val angle by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2400, easing = LinearEasing),
                        ),
                        label = "fanRotation",
                    )
                    QQ3Icon(IconKind.Fan, QQ3Colors.Accent, modifier = Modifier.rotate(angle), size = 17.dp)
                } else {
                    QQ3Icon(IconKind.Thermometer, QQ3Colors.Accent, size = 17.dp)
                }
            }
        }
        Spacer(Modifier.height(QQ3Spacing.sm))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                temperature.toString(),
                fontSize = QQ3Type.Metric,
                fontWeight = FontWeight.Bold,
                color = if (on) QQ3Colors.Accent else QQ3Colors.Ink,
            )
            Text(
                "℃",
                fontSize = QQ3Type.Value,
                color = if (on) QQ3Colors.Accent else QQ3Colors.Ink,
                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "$stateText · $parkingText",
            fontSize = QQ3Type.Micro,
            color = QQ3Colors.InkSecondary,
            maxLines = 1,
        )
    }
}

/** 胎压监测卡：四轮告警状态 + 说明（纯展示，无二级页）。 */
@Composable
private fun TyreSummaryCard(
    snapshot: VehicleSnapshot,
) {
    val warning = snapshot.tyreWarning
    val statusText = when (warning) {
        true -> "告警"
        false -> "正常"
        null -> "未知"
    }
    val statusColor = when (warning) {
        true -> QQ3Colors.Danger
        false -> QQ3Colors.Success
        null -> QQ3Colors.InkSecondary
    }
    SurfaceCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "胎压监测",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
            )
            Spacer(Modifier.weight(1f))
            Text(statusText, fontSize = QQ3Type.Meta, color = statusColor)
        }
        Spacer(Modifier.height(QQ3Spacing.md))
        TyreAlarmRow(tyreAlarms = snapshot.tyreAlarms)
        Spacer(Modifier.height(QQ3Spacing.sm))
        Text(
            "QQ3 仅提供四轮告警状态，不提供胎压数值",
            fontSize = QQ3Type.Micro,
            color = QQ3Colors.InkSecondary,
        )
    }
}

/** 行程记录入口。 */
@Composable
private fun TripEntryCard(onClick: () -> Unit) {
    SurfaceCard(
        modifier = Modifier.clickable(onClickLabel = "打开行程记录", onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(QQ3Colors.AccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                QQ3Icon(IconKind.Location, QQ3Colors.Accent, size = 20.dp)
            }
            Spacer(Modifier.width(QQ3Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    "行程记录",
                    fontSize = QQ3Type.Value,
                    fontWeight = FontWeight.Medium,
                    color = QQ3Colors.Ink,
                )
                Text(
                    "查看历史行程与轨迹",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
            QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 18.dp)
        }
    }
}
