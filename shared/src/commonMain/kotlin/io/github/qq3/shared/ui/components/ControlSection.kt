package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
 * 车门与车窗控制区：**一张卡**内两行，左侧小标签标明作用对象。
 *
 * 为什么把两组收进同一张卡（而不是各自一行平铺）：
 * 控制页要求一屏内看全「车锁 / 车窗 / 空调 / 电量」，原来两组各自带一个
 * 区块标题 + 大内边距，仅这两组就吃掉 240dp，电量管理被挤到导航栏后面。
 * 收进一张卡后省下约 60dp，同时「同属车身控制」这件事由卡片边界表达，
 * 比两个标题更省地方也更强。
 *
 * 分组依据仍是**作用对象**而非操作频率：车锁 2 个动作作用于全车门锁，
 * 车窗 3 个动作作用于四门车窗，靠左侧标签区分，不混在一排。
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
     * 已下发、车端尚未回报的档位。
     *
     * 显示优先级：意图值 > 车端上报值。理由与空调温度一致——下发后要等车辆
     * 执行 + 下一次上报（实测约 10 秒一轮），这段空档里若只显示车端旧值，
     * 用户看到的就是「点了没反应」。意图值由 App 层在车端回报后退场。
     */
    pendingWindowMode: WindowMode? = null,
) {
    var pending by remember { mutableStateOf<ControlAction?>(null) }

    fun trigger(action: ControlAction) {
        if (action.requiresConfirm) pending = action else onAction(action)
    }

    // 意图值压住车端值；没有待上报时才跟车端。
    val windowMode = pendingWindowMode ?: snapshot.windowMode

    SurfaceCard(modifier = modifier) {
        // ---- 车锁 ----
        ControlGroup(label = "车锁") {
            val locked = snapshot.doorLocked == true
            ControlButton(
                icon = IconKind.Lock,
                label = "上锁",
                active = locked,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.LOCK) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                icon = IconKind.Unlock,
                label = "解锁",
                active = snapshot.doorLocked == false,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.UNLOCK) },
                modifier = Modifier.weight(1f),
                danger = true,
            )
            // 寻车挤在这一行，而不是独占一行：它只是一个一次性触发的按钮，
            // 独占一行要吃掉约 70dp，正是控制页超出一屏的原因（2026-12-13 实测）。
            // 和门锁同排也说得通——都是「车停在场子里」时做的事。
            //
            // 它需要控制密码，所以不走 trigger()（那条路只有「直接发」和
            // 「二次确认后发」），而是交给 App 层弹密码框。
            ControlButton(
                icon = IconKind.Horn,
                label = "鸣笛",
                // 寻车没有「当前状态」，永远不高亮
                active = false,
                enabled = enabled && !busy,
                onClick = onFindCar,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 车窗 ----
        //
        // 三个按钮的选中态全部由车端上报的 [WindowMode] 驱动，因此天然互斥——
        // 任意时刻最多一个亮。2026-12-11 实车核实四门 `*WindowState` 后才有这个能力：
        // 此前只知道「是否全关」，留缝与全开无法区分，只能把两者的 active 写死 false
        // （用户反馈的 bug：点留缝车窗降了，按钮却没有任何反馈）。
        ControlGroup(label = "车窗") {
            ControlButton(
                icon = IconKind.Window,
                label = "关窗",
                active = windowMode == WindowMode.Closed,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_CLOSE) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                icon = IconKind.Vent,
                label = "留缝",
                active = windowMode == WindowMode.Vent,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_VENT) },
                modifier = Modifier.weight(1f),
            )
            ControlButton(
                icon = IconKind.WindowOpen,
                label = "开窗",
                active = windowMode == WindowMode.Open,
                enabled = enabled && !busy,
                onClick = { trigger(ControlAction.WINDOW_OPEN) },
                modifier = Modifier.weight(1f),
                danger = true,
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
        } else if (pendingWindowMode != null) {
            // 意图值生效期间必须说清「车还没确认」。
            // 不然用户会以为那盏亮着的按钮就是车的真实位置——而它只是
            // 我们刚发出去的意图（车辆离线时尤其容易误读）。
            Spacer(Modifier.height(QQ3Spacing.sm))
            Text(
                "车窗指令已下发，等待车辆上报确认",
                fontSize = QQ3Type.Meta,
                color = QQ3Colors.InkSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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

/**
 * 卡内一行控制：左侧固定宽度的标签 + 右侧平铺按钮。
 *
 * 标签宽度取 30dp（两个汉字 11sp ≈ 22dp，留 8dp 呼吸），固定宽度让上下两行
 * 的按钮左边缘对齐——否则「车锁」比「车窗」窄，两行按钮会错位。
 */
@Composable
private fun ControlGroup(
    label: String,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = QQ3Type.Meta,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.width(30.dp),
        )
        Spacer(Modifier.width(QQ3Spacing.xs))
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            content = content,
        )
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
