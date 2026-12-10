package io.github.qq3.shared

import io.github.qq3.shared.ui.pollIntervalMs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 车况自动同步的间隔决策。
 *
 * 这几个候选间隔的优先级是「错了也不会崩、但会一直悄悄浪费请求」的那类逻辑，
 * 靠肉眼审查很难发现回归（比如把离线的退避去掉，界面看起来毫无异常）。
 * 因此把它抽成纯函数并在这里钉住。
 *
 * 优先级：离线 > 控制页+空调 > 充电中 > 平常。
 */
class PollIntervalTest {

    private val air = 15_000L
    private val charging = 30_000L
    private val idle = 5 * 60_000L
    private val offline = 15 * 60_000L

    @Test
    fun offlineBacksOffMost() {
        // 车辆离线时云端快照不会变，即便快照里还挂着「充电中」也要退避——
        // 那份数据已经不可信，高频刷新只会白打服务端。
        assertEquals(
            offline,
            pollIntervalMs(
                controlPageVisible = false,
                airOn = false,
                charging = false,
                offline = true,
            ),
        )
        assertEquals(
            offline,
            pollIntervalMs(
                controlPageVisible = true,
                airOn = true,
                charging = true,
                offline = true,
            ),
            "离线优先级最高，其他条件都不该把它拉回高频",
        )
    }

    @Test
    fun controlPageWithAirIsFastest() {
        // 空调双向同步：车机改温度后手机要尽快跟上
        assertEquals(
            air,
            pollIntervalMs(
                controlPageVisible = true,
                airOn = true,
                charging = false,
                offline = false,
            ),
        )
    }

    @Test
    fun chargingUsesThirtySeconds() {
        assertEquals(
            charging,
            pollIntervalMs(
                controlPageVisible = false,
                airOn = false,
                charging = true,
                offline = false,
            ),
        )
    }

    @Test
    fun chargingWhileLookingAtControlPageStaysFast() {
        // 充电中 + 控制页 + 空调开：取更快的那个（空调的 15 秒）
        assertEquals(
            air,
            pollIntervalMs(
                controlPageVisible = true,
                airOn = true,
                charging = true,
                offline = false,
            ),
        )
        // 充电中 + 控制页但空调关：空调同步不需要，回到充电的 30 秒
        assertEquals(
            charging,
            pollIntervalMs(
                controlPageVisible = true,
                airOn = false,
                charging = true,
                offline = false,
            ),
        )
    }

    @Test
    fun idleIsSlowestOnline() {
        assertEquals(
            idle,
            pollIntervalMs(
                controlPageVisible = false,
                airOn = false,
                charging = false,
                offline = false,
            ),
        )
    }

    @Test
    fun airOnAloneDoesNotSpeedUpOutsideControlPage() {
        // 空调开着但用户在看别的页面：没有双向同步需求，不该 15 秒轮询
        assertEquals(
            idle,
            pollIntervalMs(
                controlPageVisible = false,
                airOn = true,
                charging = false,
                offline = false,
            ),
        )
    }

    @Test
    fun intervalsAreOrderedSensibly() {
        // 防止将来调参时把顺序调反（比如让 idle 比 charging 还快）
        assertTrue(air < charging, "空调同步应快于充电同步")
        assertTrue(charging < idle, "充电应快于平常")
        assertTrue(idle < offline, "离线应比平常更慢")
    }
}
