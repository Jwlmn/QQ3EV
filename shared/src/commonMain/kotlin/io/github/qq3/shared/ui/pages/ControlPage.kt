package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.qq3.shared.AirTemperature
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.ui.components.AirControlBlock
import io.github.qq3.shared.ui.components.BatteryCard
import io.github.qq3.shared.ui.components.ChargeScheduleCard
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.PageTitle
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/** 温度可选范围（15=LO、31=HI），与仓库层本地钳制保持一致。 */
private val TEMP_RANGE = AirTemperature.LO..AirTemperature.HI

/**
 * 远程控制页：车身控制 / （空调 + 预约充电）/ 电量，三块全部内联。
 *
 * 曾经空调是独立二级页（`Route.Air`），电量管理也曾是独立二级页
 * （`Route.Battery`），都需要「点入口 → 再操作」两步。现在两个二级页都已取消。
 *
 * ## 布局取舍：为什么是「一宽 + 一对并排」
 *
 * 第一版把车锁车窗、空调、电量、预约四块竖着排满整行，内容约 520dp 起步，
 * 屏幕放不下只能滚。空调去掉制冷/制热后只剩「状态 + 温度」，竖排会让卡片
 * 内部出现大片横向空白——信息密度掉下来了，高度却没降。
 *
 * 两张卡用 [IntrinsicSize.Max] 取等高：右侧预约卡内容天然更高，左侧空调卡
 * 必须跟着拉满（子项要显式 `.fillMaxHeight()`，否则 weight 只管宽度、
 * 卡片会停在自身内容高度，底边错位——2026-12-10 真机截到过这种参差）。
 *
 * 现在的排法是按**信息性质**分组：
 *
 * 1. 车锁 / 车窗：动作类，整行铺开，三个按钮并排需要宽度
 * 2. 空调 ∥ 预约充电：都是**长期生效的设置**，并排；两张卡高度用
 *    [IntrinsicSize.Max] 对齐，不会一高一矮参差
 * 3. 电量：当下读数，整行铺开，2×2 明细网格需要宽度
 *
 * 这样比全竖排少一行卡的高度，而每一块都还在拇指与视线的主轴上。
 *
 * ## 为什么不把电量也塞进第 2 行
 *
 * 试过三列并排：电量卡里的「综合续航 / CLTC / 电池温度 / 充电枪」四格
 * 半宽就已经折行，三列宽度下只能显示两格，信息反而变少。
 * 电量是一眼扫读的数字组，值得独占一行。
 *
 * ## 状态必须由调用方持有
 *
 * 温度与预约草稿都由 App 层传入：切 Tab 时 ControlPage 会离开组合树，
 * `rememberSaveable` 在那种场景下不保证存活（实测切走再回来会跳回默认值），
 * 预约草稿若留在本页，用户改完时段切个 Tab 回来就白改了。
 */
@Composable
fun ControlPage(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onAction: (ControlAction) -> Unit,
    airTemperature: Int,
    onAirTemperatureChange: (Int) -> Unit,
    onTurnOnAir: (temperature: Int) -> Unit,
    /** 预约草稿（含总开关/时段）；null 表示服务端计划尚未读到。 */
    chargeDraft: ChargeSchedule?,
    /** 草稿与车端计划是否已不同：决定「保存计划」是否出现。 */
    chargeDraftDirty: Boolean,
    onChargeDraftChange: (ChargeSchedule) -> Unit,
    onSaveChargeSchedule: () -> Unit,
    /** 预约计划正在保存：只用于把「保存」变成「保存中…」，不锁其它控件。 */
    chargeSaving: Boolean = false,
    /** 车况快照距今分钟数；null 表示无法判断。传给空调区标注时效。 */
    dataAgeMinutes: Long? = null,
    /** 本次会话刚下发过「开启空调」，但车况还没反映出开启。 */
    justCommandedAirOn: Boolean = false,
    /** 已下发但车端尚未确认的温度；非空时界面显示它而不是车端旧值。 */
    airPendingTemperature: Int? = null,
    /**
     * 车窗：已下发但车端尚未回报的档位；非空时该按钮立即点亮并标注待上报。
     *
     * 语义是「意图」而非「事实」，见 App.kt 里 pendingWindowMode 的说明。
     */
    pendingWindowMode: WindowMode? = null,
    /**
     * 车锁：已下发但车端尚未回报的意图；非空时按钮立即显示该状态并标注待上报。
     *
     * 语义与 [pendingWindowMode] 一致，见 App.kt 里 pendingDoorLocked 的说明。
     */
    pendingDoorLocked: Boolean? = null,
    /**
     * 需要控制密码的动作被点击（寻车、充电启停）。
     *
     * 这类动作不走 [onAction]：要先弹密码框，由 App 层接管。
     */
    onCredentialAction: (ControlAction) -> Unit = {},
) {
    val airOn = snapshot.airOn == true

    QQ3PullRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(QQ3Colors.Canvas)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = QQ3Spacing.md),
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
                pendingWindowMode = pendingWindowMode,
                pendingDoorLocked = pendingDoorLocked,
                onFindCar = { onCredentialAction(ControlAction.FIND_CAR) },
            )

            // ---- 空调 ∥ 预约充电 ----
            //
            // IntrinsicSize.Max：两张卡按内容里较高的那张等高。不用它的话，
            // 左侧空调卡（标题/状态/温度三行）会比右侧预约卡矮一截，
            // 卡片底边错位在并排布局里非常显眼。
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
            ) {
                AirControlBlock(
                    airOn = airOn,
                    temperature = airTemperature,
                    temperatureRange = TEMP_RANGE,
                    busy = busy,
                    enabled = true,
                    onTemperatureChange = onAirTemperatureChange,
                    onToggle = {
                        // 开 → 用当前温度下发；关 → 走 AIR_OFF 白名单动作
                        if (airOn) onAction(ControlAction.AIR_OFF)
                        else onTurnOnAir(airTemperature)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    dataAgeMinutes = dataAgeMinutes,
                    justCommandedOn = justCommandedAirOn,
                    pendingTemperature = airPendingTemperature,
                )

                ChargeScheduleCard(
                    draft = chargeDraft,
                    // 传 chargeSaving 而不是全局 busy：保存回执最长 30 秒，
                    // 用 busy 会连带禁用时间加减，用户会以为界面卡死了。
                    busy = chargeSaving,
                    dirty = chargeDraftDirty,
                    onDraftChange = onChargeDraftChange,
                    onSave = onSaveChargeSchedule,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // ---- 电量：整行 ----
            BatteryCard(snapshot = snapshot)

            // 尾部不再加留白：内容区本来就止于导航栏上方（见 App 的 Column +
            // weight(1f)），导航栏还有一条 1dp 发丝线做分隔。再垫 8dp 只会在
            // 页面放得下时白占高度、放不下时推进滚动距离，没有收益。
        }
    }
}
