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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 温度步进器：中间大号数字，两侧「−」「+」圆形按钮。
 *
 * 设计取舍（用户明确要求）：
 * - **数字本身不可输入**，只能点两侧加减。协议对温度只定义了「字符串」，
 *   没有登记合法取值范围与非法值行为；让用户手打「LO」「abc」「99」
 *   再在本地纠正，是把一个无法验证的输入面直接暴露给车端。
 * - 区间取 16–30℃，与 [io.github.qq3.shared.QQ3Repository] 的本地钳制一致。
 * - 到达上下限时对应按钮变灰，而不是继续点击后静默无反应——
 *   用户要能看出「已经到头了」，而不是以为点击没生效。
 *
 * ⚠️ 已知待办：实车空调面板在 16℃ 以下/30℃ 以上还有 LO / HI 两个档位。
 * 协议 `air` 端点上存在 `rapidCold` / `rapidHeat` 两个字符串字段，
 * 但**取值编码与「是否为 LO/HI 的云端表达」均未验证**（无 enum、
 * 无 observed_values、live_verified=false），因此这里先不接入。
 * 等实车取样确认编码后，在 [onLo]/[onHi] 位置补上即可。
 */
@Composable
fun TemperatureStepper(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * 紧凑模式：数字 28sp、按钮 36dp、去掉区间小字。
     *
     * 用于控制页把「模式 + 温度」并排成一行（见 [AirControlBlock]）。
     * 尺寸是权衡后的下限：按钮 36dp 仍在拇指可靠点击范围内，
     * 数字 28sp 在 1.3 倍系统字号下也不会被挤成两行。
     */
    compact: Boolean = false,
) {
    val accent = if (enabled) QQ3Colors.Accent else QQ3Colors.InkSecondary
    val numberSize = if (compact) 28.sp else 40.sp
    val unitSize = if (compact) 13.sp else 18.sp
    val buttonSize = if (compact) 36.dp else 44.dp

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        StepperButton(
            symbol = "−",
            enabled = enabled && value > range.first,
            onClick = { onValueChange((value - 1).coerceIn(range.first, range.last)) },
            size = buttonSize,
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = if (compact) QQ3Spacing.sm else QQ3Spacing.lg),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    value.toString(),
                    fontSize = numberSize,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                Text(
                    "℃",
                    fontSize = unitSize,
                    color = accent,
                    modifier = Modifier.padding(bottom = if (compact) 2.dp else 6.dp, start = 2.dp),
                )
            }
            // 区间小字在紧凑模式下去掉：一行已经有三处信息（模式/数字/按钮），
            // 16–30℃ 属于「第一次用需要、之后不看」的说明，省掉这 14dp。
            if (!compact) {
                Text(
                    "${range.first} – ${range.last}℃",
                    fontSize = 10.sp,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        StepperButton(
            symbol = "+",
            enabled = enabled && value < range.last,
            onClick = { onValueChange((value + 1).coerceIn(range.first, range.last)) },
            size = buttonSize,
        )
    }
}

/**
 * 加减按钮：圆形，默认 44dp 触摸目标（紧凑模式下 36dp）。
 *
 * 用两个 Box 拼出「−」而不是文本字符：等宽字体缺字时 U+2212 可能
 * 渲染成方框，自绘更稳。
 */
@Composable
private fun StepperButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp = 44.dp,
) {
    val bg = if (enabled) QQ3Colors.AccentSoft else QQ3Colors.SurfaceMuted
    val fg = if (enabled) QQ3Colors.AccentStrong else QQ3Colors.InkSecondary.copy(alpha = 0.4f)
    val glyph = if (size < 44.dp) 13.dp else 16.dp

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        // 横杠是两者共有；「+」再叠一条竖杠
        Box(
            Modifier
                .size(width = glyph, height = 2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(fg),
        )
        if (symbol == "+") {
            Box(
                Modifier
                    .size(width = 2.dp, height = glyph)
                    .clip(RoundedCornerShape(1.dp))
                    .background(fg),
            )
        }
    }
}

/**
 * 空调模式选择：制冷 / 制热 两枚并排。
 *
 * 与温度步进器分开成两块，是因为模式切换会改变车辆实际执行机构
 * （压缩机 vs PTC），比调 1℃ 的语义重得多，视觉上不该混在同一个控件里。
 *
 * ⚠️ 选中态必须用**实心 Accent + 白字**，不能用浅色底：
 * 早期用 QQBlueSoft 做选中底，与未选中的浅米色亮度只差 0.44%，
 * 两者都是近白色，在手机上根本看不出哪个被选中（实测用户反馈「点了没反应」）。
 *
 * ⚠️ [selectedIndex] 允许为 **-1**，表示「当前没有选项被选中」。
 * 这不是异常态，而是 QQ3 的真实情况：车况 62 个字段里没有任何制冷/制热标志，
 * 车端模式无从得知。此时若强行高亮某一项（例如因为 airType="0" 是默认值），
 * 就会出现「车在制热、界面高亮制冷」的假信息。宁可都不选。
 */
@Composable
fun AirModeSelector(
    modes: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * 紧凑模式：只留模式名，去掉下方执行机构说明。
     *
     * 用于控制页把「模式 + 温度」并排成一行（见 [AirControlBlock]）。
     * 此时每个选项只有约 65dp 宽，那句 14 字说明会折成三行；
     * 说明本身不丢，改由状态行副标题呈现当前所选模式的说明。
     */
    compact: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        modes.forEachIndexed { index, (label, hint) ->
            val selected = index == selectedIndex
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(QQ3Shapes.Button))
                    .background(if (selected) QQ3Colors.Accent else QQ3Colors.SurfaceMuted)
                    // 用 selectable 而非 clickable：把「已选中」暴露给无障碍服务，
                    // 也让背景色之外多一层可验证的语义（纯配色对读屏用户无效）。
                    .selectable(
                        selected = selected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = if (compact) 9.dp else QQ3Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    label,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) Color.White else QQ3Colors.InkSecondary,
                    maxLines = 1,
                )
                if (!compact) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        hint,
                        fontSize = 9.sp,
                        // 选中态底是实心蓝，副标题必须跟着变白，否则蓝底深灰字看不清
                        color = if (selected) Color.White.copy(alpha = 0.85f) else QQ3Colors.InkSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 空调开关图标按钮：圆角方块，开启态填 QQ 蓝。 */
@Composable
fun AirPowerButton(
    on: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        !enabled -> QQ3Colors.SurfaceMuted
        on -> QQ3Colors.Accent
        else -> QQ3Colors.SurfaceMuted
    }
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
        on -> Color.White
        else -> QQ3Colors.Ink
    }

    Box(
        modifier = modifier
            .size(52.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(bg)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        QQ3Icon(IconKind.Power, fg, size = 26.dp)
    }
}
