package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 车身控制卡：**三个并排的单按钮多状态控件**——车锁 / 车窗 / 鸣笛。
 *
 * ## 为什么是「一个按钮显示状态、点了做相反的事」
 *
 * 之前是两行各三个按钮（上锁·解锁·鸣笛 / 关窗·留缝·开窗），每个按钮只表达
 * 一个动作，当前状态靠「哪个按钮亮着」间接表达，用户得先解读六个按钮才能
 * 找到要点的那个。现在每个对象只有一个按钮：
 *
 * - 图标 + 副标题直接说明**车现在是什么状态**（已上锁 / 已解锁）
 * - 点击做的是**离开当前状态**的事：已锁→解锁，已解锁→上锁
 * - 车窗有三档，一个按钮装不下「相反」的语义，所以点击弹三选一
 *
 * 状态来源仍是车端上报（`doorLock` / `*WindowState`），意图值只是填补
 * 「已下发、待上报」那段空档，见 [pendingWindowMode] / [pendingDoorLocked]。
 *
 * 只包含 QQ3 实车验证过的动作。天窗、启动车辆等不可用功能一律不出现——
 * 避免造出大量禁用按钮。鸣笛闪灯（寻车）已于 2026-12-13 验证可用，但它
 * **需要控制密码**，所以不走普通的二次确认路径。
 */
@Composable
fun ControlSection(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    enabled: Boolean,
    onAction: (ControlAction) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 「寻车」被点击。
     *
     * 寻车**需要控制密码**，所以不走 [onAction]：那条路径只有「直接发」和
     * 「二次确认后发」两种，而寻车要先弹密码框。由 App 层接管。
     */
    onFindCar: () -> Unit = {},
    /**
     * 已下发、车端尚未回报的车窗档位。
     *
     * 显示优先级：意图值 > 车端上报值。理由与空调温度一致——下发后要等车辆
     * 执行 + 下一次上报（实测约 10 秒一轮），这段空档里若只显示车端旧值，
     * 用户看到的就是「点了没反应」。意图值由 App 层在车端回报后退场。
     */
    pendingWindowMode: WindowMode? = null,
    /**
     * 已下发、车端尚未回报的车锁意图；null 表示没有挂起的意图。
     *
     * 与 [pendingWindowMode] 同一套语义：受理即显示，车端回报一致后由 App 层
     * 清除，超时兜底。
     */
    pendingDoorLocked: Boolean? = null,
) {
    var pending by remember { mutableStateOf<ControlAction?>(null) }
    var showWindowPicker by remember { mutableStateOf(false) }

    fun trigger(action: ControlAction) {
        if (action.requiresConfirm) pending = action else onAction(action)
    }

    // 意图值压住车端值；没有待上报时才跟车端。
    val windowMode = pendingWindowMode ?: snapshot.windowMode
    val doorLocked = pendingDoorLocked ?: snapshot.doorLocked

    SurfaceCard(modifier = modifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            // ---- 车锁 ----
            //
            // 显示当前状态，点击执行相反动作：已解锁 → 点它去上锁；已上锁 → 点它去解锁。
            // doorLocked 为 null（离线 / 字段缺失）时副标题写「未知」，点击默认上锁——
            // 「锁上」是更安全的那一侧，宁可多锁一次，不能让用户以为锁了却没锁。
            StatusControlButton(
                icon = if (doorLocked == false) IconKind.Unlock else IconKind.Lock,
                title = "车锁",
                stateText = when (doorLocked) {
                    true -> "已上锁"
                    false -> "已解锁"
                    null -> "未知"
                },
                // 已上锁 → 点它去解锁（危险侧）；已解锁 / 未知 → 点它去上锁（安全侧）
                danger = doorLocked == true,
                enabled = enabled && !busy,
                onClick = { trigger(if (doorLocked == false) ControlAction.LOCK else ControlAction.UNLOCK) },
                modifier = Modifier.weight(1f),
            )

            // ---- 车窗 ----
            //
            // 三档装不进「相反」语义，点击弹三选一。
            // 图标与副标题跟车端上报（意图值优先）走；过渡 / 未知时图标回到「关窗」，
            // 副标题如实写「切换中」/「未知」，不假装知道当前档位。
            StatusControlButton(
                icon = when (windowMode) {
                    WindowMode.Vent -> IconKind.Vent
                    WindowMode.Open -> IconKind.WindowOpen
                    else -> IconKind.Window
                },
                title = "车窗",
                stateText = when (windowMode) {
                    WindowMode.Closed -> "已关闭"
                    WindowMode.Vent -> "留缝中"
                    WindowMode.Open -> "已打开"
                    WindowMode.Transition -> "切换中"
                    WindowMode.Unknown -> "未知"
                },
                enabled = enabled && !busy,
                onClick = { showWindowPicker = true },
                modifier = Modifier.weight(1f),
            )

            // ---- 鸣笛（寻车）----
            //
            // 它需要控制密码，所以不走 trigger()（那条路只有「直接发」和
            // 「二次确认后发」），而是交给 App 层弹密码框。
            // 它也没有「当前状态」，副标题只提示需要密码。
            StatusControlButton(
                icon = IconKind.Horn,
                title = "寻车",
                stateText = "需要密码",
                enabled = enabled && !busy,
                onClick = onFindCar,
                modifier = Modifier.weight(1f),
            )
        }

        if (busy) {
            Spacer(Modifier.height(QQ3Spacing.sm))
            Text(
                "正在下发指令…",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.Accent,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (pendingWindowMode != null || pendingDoorLocked != null) {
            // 意图值生效期间必须说清「车还没确认」。
            // 不然用户会以为按钮上显示的就是车的真实状态——而它只是
            // 我们刚发出去的意图（车辆离线时尤其容易误读）。
            Spacer(Modifier.height(QQ3Spacing.sm))
            Text(
                "指令已下发，等待车辆上报确认",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // 车窗三选一：选了某档之后进入既有的二次确认，和之前直接点「关窗」等按钮一样。
    if (showWindowPicker) {
        AlertDialog(
            onDismissRequest = { showWindowPicker = false },
            title = { Text("车窗") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.xs)) {
                    WindowChoice(
                        icon = IconKind.Window,
                        label = "关窗",
                        current = windowMode == WindowMode.Closed,
                        enabled = !busy,
                        onClick = {
                            showWindowPicker = false
                            trigger(ControlAction.WINDOW_CLOSE)
                        },
                    )
                    WindowChoice(
                        icon = IconKind.Vent,
                        label = "留缝",
                        current = windowMode == WindowMode.Vent,
                        enabled = !busy,
                        onClick = {
                            showWindowPicker = false
                            trigger(ControlAction.WINDOW_VENT)
                        },
                    )
                    WindowChoice(
                        icon = IconKind.WindowOpen,
                        label = "开窗",
                        current = windowMode == WindowMode.Open,
                        enabled = !busy,
                        onClick = {
                            showWindowPicker = false
                            trigger(ControlAction.WINDOW_OPEN)
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showWindowPicker = false }) { Text("取消") }
            },
        )
    }

    // 二次确认：车锁与车窗的全部 5 个动作
    //
    // 文案不再说「危险操作」——上锁、关窗并不危险，它们是**不可逆的实车动作**
    // （钥匙不在身上时上锁会把人挡在车外，关窗会夹到伸出的手）。
    // 让用户确认的重点是「这条指令会真的动到车」，而不是恐吓。
    pending?.let { action ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("确认${action.label}？") },
            text = {
                Text(
                    "指令将直接下发到车辆，执行后车身状态会改变。" +
                        "请确认车辆周围无人、无遮挡，且你要操作的就是这辆车。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    onAction(action)
                }) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
            },
        )
    }
}

/** 车窗三选一里的一行：图标 + 档位名，当前档用主色底与「当前」标出。 */
@Composable
private fun WindowChoice(
    icon: IconKind,
    label: String,
    current: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .background(if (current) QQ3Colors.AccentSoft else QQ3Colors.SurfaceMuted)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = QQ3Spacing.sm, vertical = QQ3Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QQ3Icon(icon, if (current) QQ3Colors.AccentStrong else QQ3Colors.Ink, size = 22.dp)
        Spacer(Modifier.width(QQ3Spacing.sm))
        Text(
            label,
            fontSize = QQ3Type.Label,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
            color = if (current) QQ3Colors.AccentStrong else QQ3Colors.Ink,
            modifier = Modifier.weight(1f),
        )
        if (current) {
            Text("当前", fontSize = QQ3Type.Meta, color = QQ3Colors.AccentStrong)
        }
    }
}

/**
 * 单个状态控制按钮：图标 + 对象名 + 当前状态。
 *
 * 与 [ControlButton]（纯动作按钮）的区别：这里的副标题表达**车现在的状态**，
 * 而不是动作名。用户一眼就知道「车现在锁着 / 开着」，点一下做相反的事。
 *
 * - [danger]：下一步动作是危险侧（如当前已上锁、点击将解锁）时图标用红色提示
 * - 被禁用时（下发中）整体变灰
 *
 * 底色仍用 [QQ3Colors.SurfaceMuted]：嵌在白卡里，浅灰底让「可点区域」自己显形。
 */
@Composable
private fun StatusControlButton(
    icon: IconKind,
    title: String,
    stateText: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val shape = RoundedCornerShape(QQ3Shapes.Button)
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
        danger -> QQ3Colors.Danger
        else -> QQ3Colors.Ink
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(QQ3Colors.SurfaceMuted)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            // 上下 12dp + 图标 26dp + 间隔 4dp + 标题 + 间隔 2dp + 状态 ≈ 88dp 高，
            // 仍远高于 48dp 的无障碍触摸下限；一行三个按钮比原来两行矮约 40dp。
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QQ3Icon(icon, fg, size = 26.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stateText,
                fontSize = QQ3Type.Micro,
                color = if (enabled) QQ3Colors.InkSecondary else fg,
                maxLines = 1,
            )
        }
    }
}

/**
 * 单个控制按钮：自绘图标 + 文字。
 *
 * [active] 表达"当前已处于该状态"（如车窗已全关），让用户不读文字也能判断。
 *
 * 底色用 [QQ3Colors.SurfaceMuted] 而不是纯白：按钮现在嵌在白色卡片里，
 * 白底白卡只能靠描边分层，一眼看不出哪里可点；浅灰底让「可点区域」自己显形。
 * 只有选中态才加描边——未选中也描边会让卡内出现大量细线，反而更乱。
 */
@Composable
fun ControlButton(
    icon: IconKind,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val shape = RoundedCornerShape(QQ3Shapes.Button)
    val bg = when {
        active -> QQ3Colors.AccentSoft
        else -> QQ3Colors.SurfaceMuted
    }
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
        active -> QQ3Colors.AccentStrong
        danger -> QQ3Colors.Danger
        else -> QQ3Colors.Ink
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            // 选中态用主色描边：只靠浅蓝底在手机上分辨不出来（实测踩过）。
            .then(
                if (active) Modifier.hairlineBorder(shape, QQ3Colors.Accent) else Modifier
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            // 上下 10dp + 图标 24dp + 间隔 4dp + 文字 ≈ 61dp 高，
            // 仍远高于 48dp 的无障碍触摸下限，同时把两组按钮从 176dp 压到 122dp。
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QQ3Icon(icon, fg, size = 24.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                fontSize = QQ3Type.Label,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/**
 * 区块标题：小型 overline 风格，画在**卡片之外**。
 *
 * 刻意比正文轻——区块的归属感由留白与卡片分组承担，
 * 标题只做安静的注脚，不与内容抢视觉。
 *
 * ⚠️ 优先用 [SectionCard]（标题画在卡内）。只有一种情况该用本组件：
 * **一个标题下有多张卡**，标题无法归属到单张卡时（如行程页按日期分组的列表）。
 * 单卡场景用卡外标题会让「标题管到哪」变得含糊，也白白多占一行高度。
 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = QQ3Type.Meta,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        color = QQ3Colors.InkSecondary.copy(alpha = 0.85f),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, bottom = QQ3Spacing.xs),
    )
}

/**
 * 页面大标题：Tab 根页顶部的唯一强视觉元素。
 *
 * 与 [SectionTitle] 分工明确：大标题标「我在哪一页」，小节标题标「这一块是什么」。
 * 两者字号差 9sp、字重差一档，扫一眼就能分出层级，不靠线框或色块。
 *
 * 为什么 Tab 根页要有大标题（推翻了此前「导航已标明所在页、标题无信息量」的判断）：
 * 底部导航标签只有 10sp，且位于屏幕最下沿，视线在内容区时几乎不参与识别；
 * 页面顶部没有任何锚点，从二级页返回或切 Tab 后会有「这是哪一页」的一瞬迟疑。
 * 大标题的代价约 58dp 高度，控制页实测加完仍有约 165dp 余量，不破一屏。
 *
 * 字号沿用首页与「我的」页既有的 20sp：全 App 的 Tab 根页标题必须同号，
 * 只给其中两页放大反而像是字号出错。要整体调大，改这一处即可。
 */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = QQ3Type.PageTitle,
        fontWeight = FontWeight.Bold,
        color = QQ3Colors.Ink,
        modifier = modifier
            .fillMaxWidth()
            // 顶部 16dp：Tab 根页上方就是状态栏，标题直接贴边会显得局促。
            .padding(top = QQ3Spacing.md),
    )
}
