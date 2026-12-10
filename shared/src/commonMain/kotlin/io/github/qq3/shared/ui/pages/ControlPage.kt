package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.qq3.shared.AirMode
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.AirControlBlock
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.EntryRow
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 温度可选范围。协议未定义，与仓库层本地钳制保持一致。 */
private val TEMP_RANGE = 16..30

/**
 * 远程控制页：车锁+车窗 / 空调 / 电量入口，三组**一屏内看全**。
 *
 * 曾经空调是独立二级页（`Route.Air`），需要「点空调 → 选参数 → 再点开启」
 * 三步。改为一屏后：参数与开关同屏可见，改温度不必离开控制页，
 * 也少了一次导航与一个返回层级。
 *
 * 一屏布局的做法（2026-12-10 调整）：四组内容原来按「标题 + 内容」平铺，
 * 实测内容 756dp 而可用高度只有 693dp，「电量管理」被底部导航切掉半张卡。
 * 现在按「减标题、减留白、并排」三件事压缩：
 * 1. 车锁与车窗合进同一张卡（两组同属车身控制，卡片边界替代两个标题）
 * 2. 空调的模式与温度并排成一行（同一次下发的两个参数，本就可以并列）
 * 3. 电量不再单独给标题——它只有一个入口行，标题与内容重复
 * 合计省出约 170dp，本机内容约 520dp / 可用 693dp，余量约 170dp：
 * 系统字号放大到 1.3 倍、或屏高少 100dp 的小屏机，仍能一屏看全。
 *
 * 仍保留 `verticalScroll` 兜底：小屏机或超大字号下内容会超出，
 * 那时应该能滚，而不是被硬裁——裁掉的是真实可用的控制项。
 *
 * 空调参数（模式/温度）由调用方持有并传入：切 Tab 时 ControlPage 会离开
 * 组合树，`rememberSaveable` 在那种场景下不保证存活（实测切走再回来会跳回
 * 默认值），因此状态必须提到 App 层。
 */
@Composable
fun ControlPage(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    onAction: (ControlAction) -> Unit,
    onOpenBattery: () -> Unit,
    batterySummary: String,
    airMode: AirMode,
    airTemperature: Int,
    onAirModeChange: (AirMode) -> Unit,
    onAirTemperatureChange: (Int) -> Unit,
    onTurnOnAir: (mode: AirMode, temperature: Int) -> Unit,
    /** 车况快照距今分钟数；null 表示无法判断。传给空调区块标注时效。 */
    dataAgeMinutes: Long? = null,
    /** 本次会话刚下发过「开启空调」，但车况还没反映出开启。 */
    justCommandedAirOn: Boolean = false,
) {
    val airOn = snapshot.airOn == true

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        // 区块之间用 md：合卡后每块自带 16dp 内边距，区块间再给 lg 会让
        // 卡与卡之间的缝看起来比卡内留白还宽，视觉上像被切成了三段。
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        // 大标题：标「我在哪一页」。底部导航标签只有 10sp 且在最下沿，
        // 视线在内容区时几乎不参与识别，顶部需要一个锚点。
        PageTitle("远程控制")

        ControlSection(
            snapshot = snapshot,
            busy = busy,
            enabled = true,
            onAction = onAction,
        )

        // ---- 空调：独立区块 ----
        AirControlBlock(
            airOn = airOn,
            mode = airMode,
            temperature = airTemperature,
            temperatureRange = TEMP_RANGE,
            busy = busy,
            enabled = true,
            onModeChange = onAirModeChange,
            onTemperatureChange = onAirTemperatureChange,
            onToggle = {
                // 开 → 用当前参数下发；关 → 走 AIR_OFF 白名单动作
                if (airOn) onAction(ControlAction.AIR_OFF)
                else onTurnOnAir(airMode, airTemperature)
            },
            dataAgeMinutes = dataAgeMinutes,
            justCommandedOn = justCommandedAirOn,
        )

        // 电量只有一个入口行，标题「电量」与行内标题「电量管理」重复，
        // 因此这里不再加区块标题（原来它单独占 26dp）。
        EntryRow(
            icon = IconKind.Plug,
            title = "电量管理",
            summary = batterySummary,
            onClick = onOpenBattery,
        )

        // 尾部只留 sm：留白是为了让最后一张卡不贴住底部导航，不是为了撑满。
        Spacer(Modifier.height(QQ3Spacing.sm))
    }
}
