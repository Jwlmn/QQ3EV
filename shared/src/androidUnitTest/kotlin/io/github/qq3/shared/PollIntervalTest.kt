package io.github.qq3.shared

import io.github.qq3.shared.ui.PAGE_IDLE_RECHECK_MS
import io.github.qq3.shared.ui.POLL_AFTER_ACTION_MS
import io.github.qq3.shared.ui.POLL_BACKOFF_MAX_MS
import io.github.qq3.shared.ui.POLL_CHARGING_MS
import io.github.qq3.shared.ui.POLL_CONTROL_PAGE_MS
import io.github.qq3.shared.ui.POLL_FAST_WINDOW_MS
import io.github.qq3.shared.ui.POLL_HOME_MS
import io.github.qq3.shared.ui.POLL_OFFLINE_MS
import io.github.qq3.shared.ui.needsVehiclePolling
import io.github.qq3.shared.ui.pollIntervalMs
import io.github.qq3.shared.ui.nav.Route
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 车况轮询间隔的判定表。
 *
 * ## 背景：三版之间的取舍
 *
 * 1. **第一版（63e6dd4）** 四档：控制页+空调 15s / 充电 30s / 平常 5min / 离线 15min。
 * 2. **第二版（a6aafa0）** 全部取消，前台恒 15s。原因是车锁被物理钥匙改变时
 *    界面不动，而车锁/车窗/电量/空调/上下线**全来自同一份快照**，客户端无法
 *    预判哪一部分何时变，所以只好一刀切取最快。
 * 3. **本版** 重新分级，但不是「按功能拆请求」——那会变成 8 个并发请求打同一个
 *    接口。而是「全局一个循环，间隔取当前最需要新鲜度的场景」，判定表见
 *    [pollIntervalMs] 的文档。
 *
 * 因此这些用例的作用是**钉住这张判定表和它的优先级**，而不是钉住"不分级"。
 *
 * ## 死掉的旧假设
 *
 * 第二版还在时，本文件里有几条用例断言"离线也要 15 秒"「控制页不是特例」。
 * 那些是**为统一 15 秒写的护栏**，现在分级回来了，它们必须跟着变。
 * 这里保留了它们要守的**真实意图**（离线不能退太远、控制页要比概览快），
 * 只是改成了分级语境下的断言。
 */
class PollIntervalTest {

    // ---------------- 页面是否需要轮询 ----------------

    @Test
    fun tripAndTrackPagesDoNotPoll() {
        // 这两页根本不显示车况，在上面打接口是纯浪费。
        // 这是唯一一处「按功能决定要不要轮询」。
        assertNull(interval(Route.Trip), "行程页不显示车况，不该轮询")
        assertNull(interval(Route.TripTrack("123")), "轨迹页不显示车况，不该轮询")
        assertNull(interval(Route.CommandHistory), "指令记录页不显示车况，不该轮询")
        assertTrue(!Route.Trip.needsVehiclePolling())
        assertTrue(!Route.TripTrack("123").needsVehiclePolling())
        assertTrue(!Route.CommandHistory.needsVehiclePolling())
    }

    @Test
    fun profilePollsBecauseItShowsBodyStatus() {
        // 「我的」页现在展示车身状态，需要跟其他概览页一样按 30 秒刷新。
        assertTrue(Route.Profile.needsVehiclePolling())
        assertEquals(POLL_HOME_MS, interval(Route.Profile))
    }

    @Test
    fun homeAndControlPagesDoPoll() {
        assertTrue(Route.Home.needsVehiclePolling())
        assertTrue(Route.Climate.needsVehiclePolling())
        assertTrue(Route.Profile.needsVehiclePolling())
        assertTrue(Route.Charging.needsVehiclePolling())
        assertTrue(Route.Location.needsVehiclePolling())
    }

    // ---------------- 优先级：从上往下第一个命中 ----------------

    @Test
    fun justActedBeatsEverything() {
        // 用户刚下发车控，正盯着屏幕等回执——此时哪怕车在充电、停在爱车页，
        // 也要用最快档。这是唯一能确定的"用户正在看"的信号。
        assertEquals(POLL_AFTER_ACTION_MS, interval(Route.Home, recentlyActed = true))
        assertEquals(
            POLL_AFTER_ACTION_MS,
            interval(Route.Climate, recentlyActed = true, charging = true, airOn = true),
        )
        assertEquals(
            POLL_AFTER_ACTION_MS,
            interval(Route.Home, recentlyActed = true, offline = true),
        )
    }

    @Test
    fun justActedDoesNotRescueAPageThatDoesNotShowVehicleState() {
        // 优先级 1 是"页面需要车况"：行程页刚点过刷新也不该开始轮询车况。
        assertNull(interval(Route.Trip, recentlyActed = true))
    }

    @Test
    fun controlPageIsFasterThanOverview() {
        // 控制页是车锁/车窗的操作台。上一版统一 15 秒就是为了解决
        // "拿物理钥匙解锁、界面不动"，这里给它比概览更快的档。
        val control = interval(Route.Climate)!!
        val home = interval(Route.Home)!!
        assertEquals(POLL_CONTROL_PAGE_MS, control)
        assertTrue(control < home, "控制页必须比爱车页快")
    }

    @Test
    fun chargingOutranksOverview() {
        // 充电中电量与功率都在变，该比概览快；
        // 但不需要比控制页快（用户没在操作，只是看趋势）。
        val chargingOnHome = interval(Route.Home, charging = true)!!
        assertEquals(POLL_CHARGING_MS, chargingOnHome)
        assertTrue(chargingOnHome < interval(Route.Home)!!, "充电中应快于普通概览")
        assertTrue(
            chargingOnHome > interval(Route.Climate)!!,
            "充电档不该快过控制页——没有用户在看锁的状态",
        )
    }

    @Test
    fun airOnAlsoTriggersTheChargingTier() {
        // 空调运行中温度/风量在变，与充电同为"数字在变"的场景。
        // 车况里还有 airTemperature 会被车机改动，手机要跟上。
        assertEquals(POLL_CHARGING_MS, interval(Route.Home, airOn = true))
    }

    @Test
    fun offlineBacksOffButNotTooFar() {
        // 回归护栏，钉住**被推翻的旧决策**：曾经"离线 → 15 分钟"，
        // 理由是快照不会变、读了也白读。但车辆重新上线本身就是要发现的
        // 事件，15 分钟会让"车刚上线"几乎不可能被及时看到。
        //
        // 本版保留轻度退避（45s），因为离线时确实什么都没变；
        // 但绝不能退到分钟级。
        val offline = interval(Route.Home, offline = true)!!
        assertEquals(POLL_OFFLINE_MS, offline)
        assertTrue(offline > interval(Route.Home)!!, "离线页应比在线时慢一点")
        assertTrue(offline <= 60_000L, "离线也不能慢过 1 分钟，否则发现不了重新上线")
    }

    @Test
    fun offlineDoesNotSlowDownControlPage() {
        // 用户正在控制页盯着，车离线不代表他不想看首页数字。
        // 如果离线把控制页也拖慢，就退回到"统一 15 分钟"那个错误上了。
        assertEquals(POLL_CONTROL_PAGE_MS, interval(Route.Climate, offline = true))
    }

    @Test
    fun chargingWinsOverOffline() {
        // 充电中 + 车辆离线：这在充电桩带 SIM 的场景下会同时成立。
        // 此时"充电进度"的诉求强于"离线退避"，取快档。
        assertEquals(
            POLL_CHARGING_MS,
            interval(Route.Home, charging = true, offline = true),
        )
    }

    // ---------------- 失败退避 ----------------

    @Test
    fun failuresBackOffExponentiallyUpToCap() {
        val base = interval(Route.Home)!!
        assertEquals(base, interval(Route.Home, failures = 0))
        assertEquals(base * 2, interval(Route.Home, failures = 1))
        assertEquals(base * 4, interval(Route.Home, failures = 2))
        assertEquals(base * 8, interval(Route.Home, failures = 3))
        // 继续翻倍会撞上限，必须停在那里而不是无限增长
        assertEquals(POLL_BACKOFF_MAX_MS, interval(Route.Home, failures = 20))
        assertTrue(interval(Route.Home, failures = 99)!! <= POLL_BACKOFF_MAX_MS)
    }

    @Test
    fun failuresNeverShortenAGap() {
        // 退避用 max 语义：已经确定的档位不该因为"失败"反而变密，
        // 否则等于"出错了就更快地打接口"，越失败压力越大。
        for (route in listOf(Route.Home, Route.Climate)) {
            val base = interval(route)!!
            for (failures in 1..10) {
                val backedOff = interval(route, failures = failures)!!
                assertTrue(
                    backedOff >= base,
                    "$route 在 $failures 次失败后间隔 ${backedOff}ms 短于基准 ${base}ms",
                )
            }
        }
    }

    @Test
    fun backoffDoesNotApplyToPagesWithoutPolling() {
        assertNull(interval(Route.Trip, failures = 5))
    }

    // ---------------- 区间与预算 ----------------

    @Test
    fun everyTierStaysWithinSaneBounds() {
        val tiers = listOf(
            "操作后" to POLL_AFTER_ACTION_MS,
            "控制页" to POLL_CONTROL_PAGE_MS,
            "充电/空调" to POLL_CHARGING_MS,
            "离线" to POLL_OFFLINE_MS,
            "爱车页" to POLL_HOME_MS,
        )
        for ((name, ms) in tiers) {
            // 下界：比 5 秒更密会明显增加限流风险
            assertTrue(ms >= 5_000L, "$name 间隔过密（${ms}ms），有限流风险")
            // 上界：比 1 分钟更稀，用户会觉得"状态不自动刷新"
            assertTrue(ms <= 60_000L, "$name 间隔过稀（${ms}ms），用户会认为没在同步")
        }
    }

    @Test
    fun controlPageRequestBudgetIsDocumented() {
        // 控制页 10 秒 = 每小时 360 次 `/asd/v1/rt/data`。
        // 若将来有人改小，这里会立刻失败，提醒先确认服务端限流。
        // ⚠️ 限流阈值至今**未实测**，这是本设计最大的不确定项。
        val perHour = 60 * 60_000L / POLL_CONTROL_PAGE_MS
        assertEquals(360L, perHour, "每小时请求数应与文档一致")
        assertTrue(perHour <= 400, "控制页每小时不应超过 400 次")
    }

    @Test
    fun fastWindowIsShort() {
        // 5 秒档只在操作后一小段时间生效。窗口若太长，等于常态 5 秒轮询，
        // 请求量会失控；太短则"按下锁车→界面跟上"这段没被覆盖。
        assertTrue(POLL_FAST_WINDOW_MS >= 30_000L, "窗口太短，覆盖不到车控回执落地")
        assertTrue(POLL_FAST_WINDOW_MS <= 120_000L, "窗口太长，等于常态 5 秒轮询")
    }

    @Test
    fun idleRecheckIsShort() {
        // 停在行程页时靠这个周期复查"是否已切回需要车况的页"。
        // 太长会让用户切回控制页后有明显延迟才开始快节奏。
        assertTrue(PAGE_IDLE_RECHECK_MS <= 3_000L, "切页响应会变迟钝")
    }

    // ---------------- 辅助 ----------------

    private fun interval(
        route: Route,
        recentlyActed: Boolean = false,
        airOn: Boolean = false,
        charging: Boolean = false,
        offline: Boolean = false,
        failures: Int = 0,
    ): Long? = pollIntervalMs(
        route = route,
        recentlyActed = recentlyActed,
        airOn = airOn,
        charging = charging,
        offline = offline,
        consecutiveFailures = failures,
    )
}
