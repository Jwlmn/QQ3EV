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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.AirMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 快照超过这个分钟数就在空调区块里标注时效（与状态页阈值一致）。 */
private const val STALE_MINUTES = 30L

/**
 * 空调控制区块（内嵌在控制页，不再有独立二级页）。
 *
 * 布局顺序按「先看状态，再改参数」：
 * 1. 顶部一行：状态点 + 文字 + 电源图标按钮（当前最主要的信息与动作）
 * 2. 模式：制冷 / 制热
 * 3. 温度：数字步进器
 *
 * 为什么不再有「运行时长」：用户明确要求去掉，默认常开、由用户自己关。
 * 协议上 `times` 字段仍然存在，但实测未验证其语义（是否真的会到点自动关），
 * 与其提供一个行为不确定的控件，不如不提供。
 *
 * 为什么温度不可手输：见 [TemperatureStepper] 的说明。
 *
 * [dataAgeMinutes] 是车况快照距今的分钟数。空调状态来自车辆上报，
 * 车辆离线或刚下电时快照会停在旧值——用户看到「已关闭」但车其实开着，
 * 十有八九是读了一份旧快照。超过 [STALE_MINUTES] 就把时间标出来，
 * 让「状态可能不准」这件事自己说话，而不是让用户怀疑开关坏了。
 *
 * [justCommandedOn] 表达「刚下发开启指令、但车辆还没上报新状态」。
 * 这一态必须单独说，不能直接显示「已关闭」：车端可能已经在吹暖风，
 * 而快照还停在指令之前，用户会以为操作失败又点一次。
 */
@Composable
fun AirControlBlock(
    airOn: Boolean,
    mode: AirMode,
    temperature: Int,
    temperatureRange: IntRange,
    busy: Boolean,
    enabled: Boolean,
    onModeChange: (AirMode) -> Unit,
    onTemperatureChange: (Int) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    dataAgeMinutes: Long? = null,
    justCommandedOn: Boolean = false,
) {
    val interactive = enabled && !busy
    // 快照旧且尚未反映刚下发的开启 → 状态是「待确认」而不是「已关闭」
    val pendingConfirm = justCommandedOn && !airOn

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Card))
            .background(QQ3Colors.Card)
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(QQ3Shapes.Card),
                ambientColor = QQ3Colors.Ink.copy(alpha = 0.06f),
                spotColor = QQ3Colors.Ink.copy(alpha = 0.08f),
            )
            .padding(QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        // ---- 状态 + 电源开关 ----
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            airOn -> QQ3Colors.Success
                            pendingConfirm -> QQ3Colors.Warning
                            else -> QQ3Colors.Neutral
                        }
                    ),
            )
            Spacer(Modifier.size(QQ3Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        airOn -> "空调运行中"
                        pendingConfirm -> "已下发开启，状态待车辆上报"
                        else -> "空调已关闭"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = QQ3Colors.Ink,
                )
                Text(
                    when {
                        airOn -> "${mode.label} · ${temperature}℃"
                        pendingConfirm -> "${mode.label} · ${temperature}℃ · 请以车端为准"
                        else -> "设置参数后点右侧开关开启"
                    },
                    fontSize = 11.sp,
                    color = QQ3Colors.InkSecondary,
                )
                // 快照偏旧时把时效标出来：状态本身没错，但可能已经过期。
                // 只在这一种情况下多一行字，新鲜时不加噪音。
                if (dataAgeMinutes != null && dataAgeMinutes >= STALE_MINUTES) {
                    Text(
                        "状态来自 ${dataAgeMinutes} 分钟前的上报",
                        fontSize = 10.sp,
                        color = QQ3Colors.Warning,
                    )
                }
            }
            AirPowerButton(
                on = airOn,
                enabled = interactive,
                onClick = onToggle,
            )
        }

        // ---- 模式 ----
        AirModeSelector(
            modes = AirMode.entries.map { it.label to it.hint },
            selectedIndex = AirMode.entries.indexOf(mode),
            onSelect = { index -> onModeChange(AirMode.entries[index]) },
            enabled = interactive,
        )

        // ---- 温度 ----
        TemperatureStepper(
            value = temperature,
            range = temperatureRange,
            onValueChange = onTemperatureChange,
            enabled = interactive,
        )
    }
}
