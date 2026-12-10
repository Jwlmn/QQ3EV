package io.github.qq3.shared

import io.github.qq3.shared.ui.SYNC_INTERVAL_MS
import io.github.qq3.shared.ui.pollIntervalMs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 车况自动同步的间隔。
 *
 * ## 为什么现在只有一条断言
 *
 * 2026-12-10 之前这里按场景分四档（控制页+空调 15s / 充电 30s / 平常 5min /
 * 离线 15min），并按「离线 > 控制页+空调 > 充电 > 平常」的优先级钉住。
 *
 * 但实车暴露了问题：用户在 App 开着时用物理钥匙解锁，界面状态不动。
 * 车锁当时没有任何快路径，只能等 5 分钟那一档。进一步排查发现更根本的
 * 事实——**车锁、车窗、电量、空调、上下线全都来自同一份车况快照**，
 * 客户端无法预判哪一部分何时会变：
 *
 * - 「没充电、空调没开」不代表门锁不会变（钥匙在手边就能变）；
 * - 「车辆离线」不代表不用读（恰恰最需要及时发现它重新上线）；
 * - 而档位切换本身要改 LaunchedEffect 的 key，一旦 key 里放了会频繁跳变的
 *   状态值，effect 反复重启会让 delay 永远走不完，反而完全不轮询。
 *
 * 结论：唯一能确定的边界是「App 在前台」。前台恒为 15 秒，其余交给
 * repeatOnLifecycle(STARTED) 在退到后台时停掉循环。
 *
 * 因此这些测试现在的作用不是「验证分级」，而是**钉住「不再分级」**：
 * 谁要是把这些参数重新拿去分支，下面的用例会立刻失败。
 */
class PollIntervalTest {

    @Test
    fun intervalIsAlwaysFifteenSeconds() {
        assertEquals(15_000L, SYNC_INTERVAL_MS, "间隔应恒为 15 秒")
    }

    @Test
    fun everyScenarioYieldsTheSameInterval() {
        // 穷举 16 种组合：四个布尔参数的所有取值。任何一档被悄悄加回来，
        // 都会有某个组合立刻不相等。
        val combos = listOf(true, false)
        for (controlPageVisible in combos) {
            for (airOn in combos) {
                for (charging in combos) {
                    for (offline in combos) {
                        assertEquals(
                            SYNC_INTERVAL_MS,
                            pollIntervalMs(
                                controlPageVisible = controlPageVisible,
                                airOn = airOn,
                                charging = charging,
                                offline = offline,
                            ),
                            "组合 control=$controlPageVisible air=$airOn " +
                                "charging=$charging offline=$offline 不该有独立档位",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun offlineNoLongerBacksOff() {
        // 本条是回归护栏，钉住一个**被推翻的旧决策**：
        // 曾经「离线 → 15 分钟」，理由是快照不会变、读了也白读。
        // 但车辆重新上线本身就是要发现的事件，而 15 分钟的等待让
        // 「车刚上线」几乎不可能被及时看到。用户明确要求统一 15 秒。
        assertEquals(
            15_000L,
            pollIntervalMs(
                controlPageVisible = false,
                airOn = false,
                charging = false,
                offline = true,
            ),
            "离线也要 15 秒——上线事件需要被及时发现",
        )
    }

    @Test
    fun controlPageIsNotASpecialCase() {
        // 曾经「控制页可见」是单独的快路径。现在所有场景同速，
        // 停不停在控制页不再影响节奏（车锁被钥匙改变时照样 15 秒跟上）。
        assertEquals(
            pollIntervalMs(
                controlPageVisible = false,
                airOn = false,
                charging = false,
                offline = false,
            ),
            pollIntervalMs(
                controlPageVisible = true,
                airOn = false,
                charging = false,
                offline = false,
            ),
        )
    }

    @Test
    fun intervalStaysWithinSaneBounds() {
        // 下界：比 5 秒更密会明显增加限流风险
        // 上界：比 1 分钟更稀，用户就会觉得「状态不刷新」
        assertTrue(SYNC_INTERVAL_MS >= 5_000L, "间隔过密，有触发限流的风险")
        assertTrue(SYNC_INTERVAL_MS <= 60_000L, "间隔过稀，用户会认为不自动同步")
    }

    @Test
    fun hourlyRequestBudgetIsDocumented() {
        // 把风险量化：15 秒一轮 = 每小时 240 次 `/asd/v1/rt/data`。
        // 若将来有人改小，这里会立刻失败，提醒先确认服务端限流。
        val perHour = 60 * 60_000L / SYNC_INTERVAL_MS
        assertEquals(240L, perHour, "每小时请求数应与文档一致")
        assertTrue(perHour <= 300, "每小时不应超过 300 次")
    }
}
