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
import io.github.qq3.shared.AirMode
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 快照超过这个分钟数就在空调区块里标注时效（与状态页阈值一致）。 */
private const val STALE_MINUTES = 30L

/**
 * 空调控制区块（内嵌在控制页，不再有独立二级页）。
 *
 * 布局按「先看状态，再改参数」排成两行：
 * 1. 状态行：状态点 + 文字 + 电源图标按钮（当前最主要的信息与动作）
 * 2. 参数行：左侧模式（制冷 / 制热），右侧温度步进器
 *
 * 为什么参数合并到一行：控制页要在一屏内放下「车锁 / 车窗 / 空调 / 电量」。
 * 原来模式占一整行、温度占一整行，加上卡内 16dp 间距，空调卡高达 210dp；
 * 并排后降到约 150dp，且「模式」与「温度」本就是同一次下发里的两个参数，
 * 并排反而比上下更符合它们的并列关系。
 *
 * 模式的补充说明（压缩机 / PTC）不再跟在选项下面：并排后每个选项只剩
 * 约 70dp 宽，塞不下那句 14 字说明。改为放进状态行副标题——关闭时显示
 * 当前所选模式的说明，运行时显示「模式 · 温度」，信息不丢，也不占额外高度。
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
 *
 * ⚠️ [reportedTemperature] 是**车况上报的设定温度**（`lAreaTemp`）。
 * 2026-12-10 实车确认：用户把车设成制热 28℃，上报就是 28.0，与操作完全一致。
 * 所以运行态的温度必须优先用它，而不是用本地步进器的值——后者只代表
 * 「我上次在 App 里选的」，用户可能是在车机上改的，两者会不一致。
 *
 * ⚠️ [reportedModeKnown] 恒为 false：车况的 62 个字段里**没有**制冷/制热模式，
 * 无从得知车端当前是哪种。运行态因此不能写出「制热 · 28℃」这种断言——
 * 2026-12-10 就出现过车在制热、界面却显示「制冷 · 24℃」的错误。
 * 该参数保留是为了将来若发现模式字段时能直接打开。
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
    /** 车况上报的设定温度；null 表示未上报或为哨兵值。 */
    reportedTemperature: Int? = null,
    /** 车况是否能提供当前模式。当前 QQ3 恒为 false（协议无此字段）。 */
    reportedModeKnown: Boolean = false,
    /**
     * 用户是否在本页改过模式。
     *
     * 决定模式按钮要不要高亮：车端模式读不到，所以「高亮」只能表示
     * 「我选了要下发的那个」，不能表示「车正在用这个」。
     * 用户没选过就都不高亮，避免凭空断言。
     */
    modeChosen: Boolean = false,
    /**
     * 已下发但车端尚未回报确认的温度。
     *
     * 双向同步里「手机 → 车端」有延迟：下发要等车辆执行、再等下一次车况上报。
     * 这段空档若直接显示车端旧值，用户会看到「按了 + 又弹回原值」，像是失败。
     * 因此本地留一份意图值压在上面，车端回报一致后由 App 层清空。
     */
    pendingTemperature: Int? = null,
    /** 已下发但车端尚未确认的模式。 */
    pendingMode: AirMode? = null,
) {
    val interactive = enabled && !busy
    // 快照旧且尚未反映刚下发的开启 → 状态是「待确认」而不是「已关闭」
    val pendingConfirm = justCommandedOn && !airOn
    // 显示优先级：本地待确认意图 > 车端上报值 > 本地步进值。
    // 空调关着时车端值无意义（关机后 lAreaTemp 会停在上次的值），所以不用它。
    val shownTemperature = when {
        pendingTemperature != null -> pendingTemperature
        airOn -> reportedTemperature ?: temperature
        else -> temperature
    }
    // 模式同理：有未确认的意图就用它，否则用调用方给的当前选择
    val effectiveMode = pendingMode ?: mode
    // 只有用户主动选过（或刚下发过）模式才高亮；否则 -1 = 都不选中
    val selectedModeIndex =
        if (modeChosen || pendingMode != null) AirMode.entries.indexOf(effectiveMode) else -1

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCardSurface(RoundedCornerShape(QQ3Shapes.Card))
            // 描边代替投影，理由见 ControlButton
            .hairlineBorder(RoundedCornerShape(QQ3Shapes.Card))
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
                        // 运行态：温度用**车端上报值**。模式读不到就不写死，
                        // 只有用户自己选过才把它当「将要下发的意图」写出来，
                        // 并明确标注这是所选而非车端实况。
                        airOn -> when {
                            reportedModeKnown -> "${effectiveMode.label} · ${shownTemperature}℃"
                            // 有待确认的模式 → 说明这是刚下发的意图，车端还没确认
                            pendingMode != null ->
                                "${effectiveMode.label}（已下发）· ${shownTemperature}℃"
                            modeChosen -> "${effectiveMode.label}（所选）· ${shownTemperature}℃"
                            else -> "设定 ${shownTemperature}℃ · 模式以车端为准"
                        }
                        // 关闭态把所选模式的执行机构说明放这里，替掉原来
                        // 选项下方那行小字（并排后没有空间，见文件头注释）
                        pendingConfirm -> "${effectiveMode.label} · ${temperature}℃ · 请以车端为准"
                        else -> "${effectiveMode.label} · ${effectiveMode.hint}"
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
            Spacer(Modifier.size(QQ3Spacing.sm))
            AirPowerButton(
                on = airOn,
                enabled = interactive,
                onClick = onToggle,
            )
        }

        // ---- 参数行：模式 + 温度 ----
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            AirModeSelector(
                modes = AirMode.entries.map { it.label to it.hint },
                selectedIndex = selectedModeIndex,
                onSelect = { index -> onModeChange(AirMode.entries[index]) },
                enabled = interactive,
                modifier = Modifier.weight(1f),
                compact = true,
            )
            TemperatureStepper(
                // 用户没动过时跟车端真实设定值（可能在车机上改过，本地值会过期）；
                // 用户按过加减后以本地值为准，否则下一次重绘又取回车端旧值，
                // 表现为「按了没反应」（2026-12-10 实测踩到）。
                value = shownTemperature,
                range = temperatureRange,
                onValueChange = onTemperatureChange,
                enabled = interactive,
                modifier = Modifier.weight(1.15f),
                compact = true,
            )
        }
    }
}
