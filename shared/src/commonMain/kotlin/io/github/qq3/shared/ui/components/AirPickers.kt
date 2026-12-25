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
) {
    val accent = if (enabled) QQ3Colors.Accent else QQ3Colors.InkSecondary
    // 字号只从主题阶梯里取（见 QQ3Type）：紧凑 28 / 常规 32 是同两档读数，
    // 单位统一用 [QQ3Type.Value]——与电量卡的「%」同档，避免出现 13sp、18sp
    // 这类阶梯外的值。
    val numberSize = if (compact) QQ3Type.Metric else QQ3Type.Display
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
            // 区间小字在紧凑模式下去掉：一行已经有三处信息（模式/数字/按钮），
            // 15–31℃ 属于「第一次用需要、之后不看」的说明，省掉这 14dp。
            if (!compact) {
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
 * 空调开启时长选择：常开 + 5 / 10 / 15 / 20 / 30 分钟。
 *
 * - `null` 表示常开（请求不携带 `times`），是此前已验证的默认行为；
 * - 固定档位而不是自由输入：协议未定义 `times` 的合法范围与单位边界，
 *   只暴露旧版客户端与 SDK 使用过的 5–30 分钟区间；
 * - 两行三列等宽按钮，避免六个选项挤在一行导致文字截断。
 */
@Composable
fun AirDurationPicker(
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        AirDuration.OPTIONS.chunked(3).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
            ) {
                rowOptions.forEach { minutes ->
                    DurationOptionChip(
                        label = AirDuration.label(minutes),
                        selected = minutes == selected,
                        enabled = enabled,
                        onClick = { onSelect(minutes) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 时长选项按钮：选中态用浅蓝底 + 强调色文字，未选中用中性底。 */
@Composable
private fun DurationOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected && enabled) QQ3Colors.AccentSoft else QQ3Colors.SurfaceMuted
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.45f)
        selected -> QQ3Colors.AccentStrong
        else -> QQ3Colors.InkSecondary
    }

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(bg)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = QQ3Type.Label,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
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
