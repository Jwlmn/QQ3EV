package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.AirTemperature
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 快照超过这个分钟数就在空调区块里标注时效（与状态页阈值一致）。 */
private const val STALE_MINUTES = 30L

/**
 * 空调控制卡（方形，与控制页左侧栏同宽）。
 *
 * ## 为什么没有制冷 / 制热
 *
 * 2026-12-10 实车确认：QQ3EV 车端**不支持**设置「是否开启 AC」，也不区分
 * 制冷 / 制热模式。协议里那个 `airType` 字段只是抓包观测到的一个固定值，
 * 没有任何手段确认它会带来什么行为差异，车况 62 个字段里也没有任何
 * 冷热标志可以回读。既然设了不生效、也读不回来，界面上摆两个按钮就只是
 * 在教用户点一个没有反馈的开关——因此整块模式选择连同 `AirMode` 枚举一起删除。
 *
 * ## 为什么是方形卡
 *
 * 去掉模式行与说明副标题后只剩「状态 + 温度」两件事，纵向两行就够。
 * 挤满整行会让卡片内部出现大片横向空白，所以改成方形：与右侧的预约充电卡
 * 并排，控制页因此少占约一张卡的高度。
 *
 * ## 温度是双向绑定的
 *
 * 温度必须**以车端为准**：用户可能在车机上把温度调了，App 这边下一次轮询
 * 就该显示新值（`lAreaTemp`，2026-12-10 实车核对：车机设 28℃ 就上报 28.0，
 * 完全一致）。但**不能直接读上报值**——同步是 App 层在「车端真的变了」时
 * 回写进 [temperature] 的，本卡只显示那一份「最后已知温度」。
 *
 * 为什么不能直接读：一是空调关着时上报值被忽略过（导致关空调跳回 24℃），
 * 二是空调刚开、车端还没执行时上报值仍是旧值（导致「设 26 却闪一下 24」）。
 * 两次都是真机实测到的，完整推演见 [AirTemperature]。
 *
 * 反向（App → 车端）靠 [pendingTemperature]：下发后要等车辆执行、再等下一轮
 * 上报，这段空档若直接显示车端旧值，用户会看到「按了 + 又弹回原值」，像是失败。
 * 所以本地留一份意图值压在上面，车端回报一致后由 App 层清空。
 *
 * ## 状态文案为什么还要区分「待上报」
 *
 * 空调状态只能靠车辆上报刷新，车辆离线或刚下电时快照会停在指令之前。实测
 * （2026-12-10）用户开了空调、车端确实在吹暖风，App 却因为读的是 36 分钟前的
 * 快照而显示「已关闭」。所以刚下发成功时不能断言「已关闭」，要说「待车辆上报」。
 *
 * 为什么不再有「运行时长」：用户明确要求去掉，默认常开、由用户自己关。
 * 协议上 `times` 字段仍然存在，但实测未验证其语义（是否真的会到点自动关），
 * 与其提供一个行为不确定的控件，不如不提供。
 *
 * 为什么温度不可手输：见 [TemperatureStepper] 的说明。
 */
@Composable
fun AirControlBlock(
    airOn: Boolean,
    temperature: Int,
    temperatureRange: IntRange,
    busy: Boolean,
    enabled: Boolean,
    onTemperatureChange: (Int) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    dataAgeMinutes: Long? = null,
    justCommandedOn: Boolean = false,
    /**
     * 已下发但车端尚未回报确认的温度。
     *
     * 双向同步里「手机 → 车端」有延迟：下发要等车辆执行、再等下一次车况上报。
     * 这段空档若直接显示车端旧值，用户会看到「按了 + 又弹回原值」，像是失败。
     * 因此本地留一份意图值压在上面，车端回报一致后由 App 层清空。
     */
    pendingTemperature: Int? = null,
) {
    val interactive = enabled && !busy
    // 快照旧且尚未反映刚下发的开启 → 状态是「待确认」而不是「已关闭」
    val pendingConfirm = justCommandedOn && !airOn
    // 显示优先级：本地待确认意图 > 最后已知温度。
    //
    // ⚠️ 这里**不能**再按 airOn 分叉，也**不能**直接读车端上报值。
    //
    // 曾经是三分支 `pending > (airOn ? reported : lastKnown)`，踩过两次坑：
    // 1. 空调关着时不读车端值 → 关空调后跳回写死的 24℃（车端 30 → 关机 → 24），
    //    而且关掉再开时下发的也是 24℃，把车端设定改掉。
    // 2. 空调一开着就直接读车端值 → 车端 24、用户设 26 再点开启，airOn 立刻
    //    变 true，显示切到车端旧快照 24，几秒后车端执行完才跳回 26（真机实测
    //    的「闪一下 24 度」）。
    //
    // 现在只认 lastKnown：它由 App 层在「车端真的变了」时回写，既跟得上车机上
    // 的改动，也不会被一份还没执行完的旧快照盖掉本地刚设的值。
    // 规则见 [AirTemperature.display]。
    val shownTemperature = AirTemperature.display(
        pending = pendingTemperature,
        lastKnown = temperature,
    )
    val stale = dataAgeMinutes != null && dataAgeMinutes >= STALE_MINUTES

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            // 描边代替投影，理由见 ControlButton
            .hairlineBorder(RoundedCornerShape(QQ3Shapes.Card))
            .padding(QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        // ---- 标题 + 电源开关 ----
        //
        // 标题与开关同一行：方形卡里纵向空间最贵，两件事各占一行会多出约 30dp。
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "空调",
                fontSize = QQ3Type.Label,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
                modifier = Modifier.weight(1f),
            )
            AirPowerButton(
                on = airOn,
                enabled = interactive,
                onClick = onToggle,
            )
        }

        // ---- 状态 ----
        //
        // 状态点 + 一行文字。不写「温度 · 模式」这种副标题：
        // 温度就在正下方的大数字里，模式已不存在（见文件头）。
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            airOn -> QQ3Colors.Success
                            pendingConfirm -> QQ3Colors.Warning
                            else -> QQ3Colors.Neutral
                        }
                    ),
            )
            Spacer(Modifier.size(QQ3Spacing.xs))
            Text(
                when {
                    airOn -> "运行中"
                    pendingConfirm -> "已下发，待上报"
                    else -> "已关闭"
                },
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = QQ3Colors.Ink,
                maxLines = 1,
            )
        }

        // 弹性留白：方形卡与右侧预约卡等高后，本卡内容天然偏少。
        // 把这段空白放在「状态」与「温度」之间，温度贴在卡片下半部，
        // 上下重心就不会全挤在顶部（否则底部空出一大块，像少渲染了什么）。
        Spacer(Modifier.weight(1f))

        // ---- 温度 ----
        //
        // 方形卡宽度只够「按钮 + 数字 + 按钮」一行，因此用紧凑步进器。
        // 温度既是显示也是唯一可调参数，放在下面留出最大的视觉权重。
        TemperatureStepper(
            value = shownTemperature,
            range = temperatureRange,
            onValueChange = onTemperatureChange,
            enabled = interactive,
            modifier = Modifier.fillMaxWidth(),
            compact = true,
        )

        // 快照偏旧时把时效标出来：状态本身没错，但可能已经过期。
        // 只在这一种情况下多一行字，新鲜时不加噪音。
        if (stale) {
            Text(
                "状态来自 ${dataAgeMinutes} 分钟前",
                fontSize = QQ3Type.Micro,
                color = QQ3Colors.Warning,
                maxLines = 1,
            )
        }
    }
}
