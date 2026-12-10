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
import io.github.qq3.shared.ui.components.BottomNavHeight
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.EntryRow
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 温度可选范围。协议未定义，与仓库层本地钳制保持一致。 */
private val TEMP_RANGE = 16..30

/**
 * 远程控制页：车锁 / 车窗 / 空调三段，全部在同一屏完成。
 *
 * 曾经空调是独立二级页（`Route.Air`），需要「点空调 → 选参数 → 再点开启」
 * 三步。改为一屏后：参数与开关同屏可见，改温度不必离开控制页，
 * 也少了一次导航与一个返回层级。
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
        // 区块之间拉开到 lg：留白把"组"分开，比细线或大标题都轻
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.lg),
    ) {
        // Tab 根页不设大标题——底部导航已标明所在页，标题占空间无信息量

        ControlSection(
            snapshot = snapshot,
            busy = busy,
            enabled = true,
            onAction = onAction,
        )

        // ---- 空调：独立区块 ----
        Column {
            SectionTitle("空调")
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
        }

        SectionTitle("电量")
        EntryRow(
            icon = IconKind.Plug,
            title = "电量管理",
            summary = batterySummary,
            onClick = onOpenBattery,
        )
        Spacer(Modifier.height(QQ3Spacing.xs))

        // 尾部留白 = 导航栏高度 + 常规间距：让最后一屏内容能滚到玻璃导航栏下方，
        // 而不是被它盖住（内容区本身没有加底部内边距，见 App.kt）。
        Spacer(Modifier.height(BottomNavHeight + QQ3Spacing.md))
    }
}
