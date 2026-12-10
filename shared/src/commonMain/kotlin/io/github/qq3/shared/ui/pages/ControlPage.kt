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
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.AirControlBlock
import io.github.qq3.shared.ui.components.BatteryChargeCard
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.PageTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 温度可选范围。协议未定义，与仓库层本地钳制保持一致。 */
private val TEMP_RANGE = 16..30

/**
 * 远程控制页：车锁+车窗 / 空调 / 电量与预约充电，三张卡全部内联。
 *
 * 曾经空调是独立二级页（`Route.Air`），电量管理也曾是独立二级页
 * （`Route.Battery`），都需要「点入口 → 再操作」两步。现在两个二级页都已取消：
 * 参数、开关、电量明细、预约时段全在同一屏，少两次导航与两个返回层级。
 *
 * ## 一屏化的历史与本轮取舍
 *
 * 2026-12-10 上午做过一版「减标题、减留白、并排」的压缩（车锁车窗合卡、空调
 * 模式与温度并排、电量只保留入口行），当时内容约 520dp / 可用 693dp，
 * 余量 170dp。本轮把电量与预约也搬进来后，内容必然超出一屏——这是**用户明确
 * 选择的取舍**：宁可滚动，也不要跳二级页。为此电量与预约合并成一张卡
 * （见 [BatteryChargeCard]），预约的时段滚轮默认收起，只在点开「修改」时展开。
 *
 * 因此本页保留 `verticalScroll` 且**不再假定一屏内放得下**。压缩手法仍全部保留
 * （合卡、并排、去重复标题），因为滚动距离越小体验越好；只是不再为「一屏」
 * 砍掉功能。
 *
 * ## 状态必须由调用方持有
 *
 * 空调参数（模式/温度）与预约草稿都由 App 层传入：切 Tab 时 ControlPage 会离开
 * 组合树，`rememberSaveable` 在那种场景下不保证存活（实测切走再回来会跳回默认值），
 * 预约草稿若留在本页，用户改完时段切个 Tab 回来就白改了。
 */
@Composable
fun ControlPage(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    onAction: (ControlAction) -> Unit,
    airMode: AirMode,
    airTemperature: Int,
    onAirModeChange: (AirMode) -> Unit,
    onAirTemperatureChange: (Int) -> Unit,
    onTurnOnAir: (mode: AirMode, temperature: Int) -> Unit,
    /** 预约草稿（含总开关/时段/重复日）；null 表示服务端计划尚未读到。 */
    chargeDraft: ChargeSchedule?,
    /** 草稿与车端计划是否已不同：决定「保存计划」是否出现。 */
    chargeDraftDirty: Boolean,
    onChargeDraftChange: (ChargeSchedule) -> Unit,
    onSaveChargeSchedule: () -> Unit,
    /** 车况快照距今分钟数；null 表示无法判断。传给空调区块标注时效。 */
    dataAgeMinutes: Long? = null,
    /** 本次会话刚下发过「开启空调」，但车况还没反映出开启。 */
    justCommandedAirOn: Boolean = false,
    /** 用户是否主动选过模式；未选过时模式按钮都不高亮（车端模式读不到）。 */
    airModeChosen: Boolean = false,
    /** 已下发但车端尚未确认的温度；非空时界面显示它而不是车端旧值。 */
    airPendingTemperature: Int? = null,
    /** 已下发但车端尚未确认的模式；非空时用它表达「将要下发/已下发的意图」。 */
    airPendingMode: AirMode? = null,
) {
    val airOn = snapshot.airOn == true

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        // 区块之间用 md：合卡后每块自带 16dp 内边距，区块间再给 lg 会让
        // 卡与卡之间的缝看起来比卡内留白还宽，视觉上像被切成了几段。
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

        // ---- 空调 ----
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
            reportedTemperature = snapshot.airTemperature,
            // 车况无模式字段（62 个字段全查过），恒为 false
            reportedModeKnown = false,
            modeChosen = airModeChosen,
            pendingTemperature = airPendingTemperature,
            pendingMode = airPendingMode,
        )

        // ---- 电量与预约充电：同一张卡 ----
        //
        // 两者本就是同一件事的两面（现在还有多少电 / 什么时候充），合并后省掉一次
        // 卡间距与一组内边距，读起来也更连贯。chargeDraft 为 null 时
        // 卡片仍会渲染电量部分，只是不出现预约表单——这比整张卡消失合理，
        // 电量不该被预约的一次读失败挡住。
        BatteryChargeCard(
            snapshot = snapshot,
            draft = chargeDraft,
            busy = busy,
            dirty = chargeDraftDirty,
            onDraftChange = onChargeDraftChange,
            onSave = onSaveChargeSchedule,
        )

        // 尾部只留 sm：留白是为了让最后一张卡不贴住底部导航，不是为了撑满。
        Spacer(Modifier.height(QQ3Spacing.sm))
    }
}
