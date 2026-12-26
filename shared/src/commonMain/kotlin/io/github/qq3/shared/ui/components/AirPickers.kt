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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.AirDuration
import io.github.qq3.shared.AirTemperature
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 温度步进器：中间大号数字，两侧「−」「+」圆形按钮。
 *
 * 设计取舍（用户明确要求）：
 * - **数字本身不可输入**，只能点两侧加减。协议对温度只定义了「字符串」，
 *   没有登记合法取值范围与非法值行为；让用户手打「LO」「abc」「99」
 *   再在本地纠正，是把一个无法验证的输入面直接暴露给车端。
 * - 区间取 15–31℃，与 [io.github.qq3.shared.QQ3Repository] 的本地钳制一致；
 *   两端对应车机面板的 `LO` / `HI`（2026-12-17 实车回读确认 15/31）。
 * - 到达上下限时对应按钮变灰，而不是继续点击后静默无反应——
 *   用户要能看出「已经到头了」，而不是以为点击没生效。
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
    /**
     * Hero 模式：数字用 [QQ3Type.Hero]、隐藏区间小字，空调页顶部使用。
     *
     * 空调页原来在 Hero 区画一个大号读数、又在卡片里画一遍步进器，
     * 同一个温度出现两次。合并后步进器直接放进 Hero，读数与加减按钮
     * 只剩这一处；[compact] 与本参数互斥（紧凑模式给卡片用）。
     */
    hero: Boolean = false,
    /**
     * Hero 模式下空调是否开启：开着时读数用点缀蓝，关着时用主文字色，
     * 让颜色本身表达「正在运行」。
     */
    active: Boolean = true,
) {
    val accent = when {
        !enabled -> QQ3Colors.InkSecondary
        hero && !active -> QQ3Colors.Ink
        else -> QQ3Colors.Accent
    }
    // 字号只从主题阶梯里取（见 QQ3Type）：紧凑 28 / 常规 32 是同两档读数，
    // Hero 40；单位统一用 [QQ3Type.Value]——与电量卡的「%」同档，避免出现 13sp、18sp
    // 这类阶梯外的值。
    val numberSize = when {
        hero -> QQ3Type.Hero
        compact -> QQ3Type.Metric
        else -> QQ3Type.Display
    }
    val unitSize = QQ3Type.Value
    val buttonSize = if (compact) 36.dp else 44.dp
    val extreme = value == AirTemperature.LO || value == AirTemperature.HI
    val label = AirTemperature.label(value)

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
                    label,
                    fontSize = numberSize,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                if (!extreme) {
                    Text(
                        "℃",
                        fontSize = unitSize,
                        color = accent,
                        modifier = Modifier.padding(bottom = if (compact) 2.dp else 6.dp, start = 2.dp),
                    )
                }
            }
            // 区间小字在紧凑/Hero 模式下去掉：紧凑模式一行已经有三处信息
            // （模式/数字/按钮），Hero 模式下方紧跟状态行；15–31℃ 属于
            // 「第一次用需要、之后不看」的说明，省掉这 14dp。
            if (!compact && !hero) {
                Text(
                    "${range.first} – ${range.last}℃",
                    fontSize = QQ3Type.Micro,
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

/** 空调开关图标按钮：圆角方块，开启态填 QQ 蓝。 */
@Composable
fun AirPowerButton(
    on: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 按钮边长，同时决定图标大小。
     *
     * 默认 44dp 是触摸目标的下限（低于这个尺寸拇指命中率明显下降）。
     * 空调卡做成方形后纵向空间变紧，调用方可以传更小的值，
     * 但**不该低于 40dp**。
     */
    size: Dp = 44.dp,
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
            .size(size)
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(bg)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        QQ3Icon(IconKind.Power, fg, size = size * 0.5f)
    }
}
