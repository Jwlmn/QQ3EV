package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 空调温度留存与显示规则。
 *
 * 这里钉住两次真机实测到的回归：
 *
 * 1. **关空调后温度跳回 24℃**（2026-12-11 首次反馈）
 *    旧实现按 `airOn` 分叉——开机显示车端 `lAreaTemp`，关机显示 App 层那个
 *    「只在用户点 ± 时被写」的本地值。车端 30℃ 从未回写它，于是关机就露出
 *    初值 24。同一根因还让「关掉再开」下发 24℃，把车端设定改掉。
 *
 * 2. **设 26℃ 开空调，先闪几秒 24℃**（2026-12-11 第二次反馈）
 *    车端 24、用户设 26 再开机，`airOn` 立刻变 true，显示切到车端快照 24，
 *    要等车端执行完才跳回 26。
 *
 * 两次都源于「直接信任一份还没反映用户意图的车端快照」。
 * 现在只有一份「最后已知温度」，且只在**车端真的变了**时才被回写。
 */
class AirTemperatureTest {

    // ---- shouldAdoptReported：车端值什么时候回写本地 ----

    @Test
    fun adoptsFirstReport() {
        // 冷启动：空调本来就关着，车端报 30 → 直接显示 30，而不是 24。
        // 这是「关机态也跟车端」的关键一步，也是原 bug 的分叉点。
        assertTrue(AirTemperature.shouldAdoptReported(reported = 30, pending = null, lastSeen = null))
    }

    @Test
    fun adoptsWhenCarChangesValue() {
        // 用户在车机上把 30 改成 28 → App 要跟随
        assertTrue(AirTemperature.shouldAdoptReported(reported = 28, pending = null, lastSeen = 30))
    }

    @Test
    fun ignoresSentinelAndMissing() {
        // 哨兵值在解析阶段已是 null，这里不再猜
        assertFalse(AirTemperature.shouldAdoptReported(reported = null, pending = null, lastSeen = 30))
        assertFalse(AirTemperature.shouldAdoptReported(reported = null, pending = null, lastSeen = null))
    }

    @Test
    fun doesNotAdoptWhileCommandInFlight() {
        // 用户刚点到 31、车端还报 30：不能跟车端，否则数字自己弹回去
        assertFalse(AirTemperature.shouldAdoptReported(reported = 30, pending = 31, lastSeen = 30))
        // 即便车端报了别的值也不抢，pending 优先（下发正在飞）
        assertFalse(AirTemperature.shouldAdoptReported(reported = 26, pending = 31, lastSeen = 30))
    }

    @Test
    fun doesNotOverwriteOfflinePresetWhileCarValueUnchanged() {
        // 关机态预调温度：用户把 30 调到 29，不会立即下发。
        // 下一轮轮询车端仍报 30 —— 若采纳就会把 29 冲掉，用户操作像没反应。
        assertFalse(AirTemperature.shouldAdoptReported(reported = 30, pending = null, lastSeen = 30))
    }

    @Test
    fun doesNotOverwriteJustSetTemperatureBeforeCarExecutes() {
        // 第二次真机回归：车端 24、用户设 26 后点开启。
        // 车端还没执行，快照仍报 24（与 lastSeen 相同）→ 不采纳，
        // 界面保住 26，不会先闪几秒 24。
        assertFalse(AirTemperature.shouldAdoptReported(reported = 24, pending = 26, lastSeen = 24))
        // 即便 pending 已被清掉（车端回报了 26 并清 pending 的那一刻），
        // 只要车端值仍是 24 也不该回退。
        assertFalse(AirTemperature.shouldAdoptReported(reported = 24, pending = null, lastSeen = 24))
        // 车端真正应用 26 后 → 采纳（此时通常已被 pending 覆盖，二者一致）
        assertTrue(AirTemperature.shouldAdoptReported(reported = 26, pending = null, lastSeen = 24))
    }

    // ---- display：界面这一次画什么 ----

    @Test
    fun keepsLastTemperatureAfterAirOff() {
        // 核心回归 1：车端 30 → 关空调 → 仍然显示 30，不是 24。
        assertEquals(30, AirTemperature.display(pending = null, lastKnown = 30))
        // 关掉再开时下发的也是 30（ControlPage 取的就是这个 lastKnown）
    }

    @Test
    fun showsPendingImmediatelyWhenTurningOn() {
        // 核心回归 2：车端 24、用户设 26 再开机 → 立刻显示 26，
        // 不等车端执行完。pending 就是为此存在的。
        assertEquals(26, AirTemperature.display(pending = 26, lastKnown = 26))
        // 即便 lastKnown 因某种原因还是旧值，pending 也要压住
        assertEquals(26, AirTemperature.display(pending = 26, lastKnown = 24))
    }

    @Test
    fun followsCarWhenNoIntentPending() {
        // 没有在飞的下发时，显示最后已知温度（已由 shouldAdoptReported 与车端同步）
        assertEquals(28, AirTemperature.display(pending = null, lastKnown = 28))
    }

    @Test
    fun neverJumpsBackToDefaultWhenCarSilent() {
        // 车端离线 / 字段为哨兵：用最后已知温度，绝不跳回初值 24
        assertEquals(30, AirTemperature.display(pending = null, lastKnown = 30))
    }

    @Test
    fun defaultIsComfortMidpoint() {
        // 初值只在「车端没上报过、用户也没调过」时出现
        assertEquals(24, AirTemperature.DEFAULT)
        assertTrue(AirTemperature.DEFAULT in QQ3Repository.MIN_TEMP..QQ3Repository.MAX_TEMP)
    }

    // ---- shouldRollbackFailedEdit：下发被拒后要不要退回旧值 ----
    //
    // 第三次真机反馈（2026-12-11）：
    // 车已启动 → 车端空调 26℃ → App 点 + 到 27 → 下发被拒（码 95
    // 「车辆已启动，无法远程执行」）→ 提示失败 **但温度停在 27℃**。
    //
    // 根因不是显示层：点 ± 时就会把「最后已知温度」改成 27（这是为了不出现
    // 「按了没反应」）。真正的问题是失败分支既没把温度退回去，也没清掉
    // pending —— 而 pending 非空会让 shouldAdoptReported 的第 2 条永远不成立，
    // 之后在车机上改温度 App 也不再跟随。

    @Test
    fun rollsBackWhenFailedValueIsStillCurrentIntent() {
        // 车端 26、用户点成 27、下发被拒 → 退回 26（编辑起点）
        assertTrue(
            AirTemperature.shouldRollbackFailedEdit(
                failedValue = 27, currentIntent = 27, baseline = 26
            )
        )
    }

    @Test
    fun rollsBackSingleClickWithNoPendingChange() {
        // 只点了一下、没有并发新点击：currentIntent 就是那一次的值
        assertTrue(
            AirTemperature.shouldRollbackFailedEdit(
                failedValue = 25, currentIntent = 25, baseline = 26
            )
        )
    }

    @Test
    fun doesNotRollbackWhenUserAlreadySetNewerValue() {
        // 27 的请求还在飞，用户又点到 28 → 27 失败了也不能退，
        // 否则会把用户刚设的 28 一起冲掉，界面自己往回跳。
        assertFalse(
            AirTemperature.shouldRollbackFailedEdit(
                failedValue = 27, currentIntent = 28, baseline = 26
            )
        )
    }

    @Test
    fun doesNotRollbackWhenIntentAlreadyCleared() {
        // pending 已被车端回报清空（说明这次写入其实是落地了的），
        // 此时不能再回滚，否则把正确结果改错。
        assertFalse(
            AirTemperature.shouldRollbackFailedEdit(
                failedValue = 27, currentIntent = null, baseline = 26
            )
        )
    }

    @Test
    fun doesNotRollbackWithoutBaseline() {
        // 没有记录编辑起点（如关机态预调，不产生下发）→ 无从回退，保持原样。
        assertFalse(
            AirTemperature.shouldRollbackFailedEdit(
                failedValue = 27, currentIntent = 27, baseline = null
            )
        )
    }

    /**
     * 端到端推演第三次实测路径：失败后温度必须回到车端值，且之后车机改温度仍跟随。
     */
    @Test
    fun failedAdjustmentRestoresCarValueAndKeepsFollowingCar() {
        var lastKnown = 26
        var lastSeen: Int? = 26
        var pending: Int? = null
        var baseline: Int? = null

        fun poll(reported: Int?) {
            if (reported != null && reported == pending) pending = null
            if (AirTemperature.shouldAdoptReported(reported, pending, lastSeen)) {
                lastKnown = reported!!
            }
            if (reported != null) lastSeen = reported
        }
        fun shown() = AirTemperature.display(pending, lastKnown)

        // 车端 26℃、空调开着
        poll(reported = 26)
        assertEquals(26, shown())

        // 用户点 + → 立刻显示 27，并压上 pending
        baseline = lastKnown
        lastKnown = 27
        pending = 27
        assertEquals(27, shown())

        // 车端拒绝（车辆已启动）→ 回滚：显示必须回到 26
        val failed = 27
        assertTrue(
            AirTemperature.shouldRollbackFailedEdit(failed, pending, baseline)
        )
        lastKnown = baseline ?: error("回滚必须有编辑起点")
        pending = null
        baseline = null
        assertEquals(26, shown(), "失败后不能停在 27")

        // ⚠️ 关键：pending 已清，之后的轮询能重新跟车端
        poll(reported = 26)
        assertEquals(26, shown())
        // 车机上调到 28 → App 跟随（若留着 pending 这里会一直显示 26/27）
        poll(reported = 28)
        assertEquals(28, shown(), "失败回滚后必须恢复跟车端")
    }

    /**
     * 端到端推演用户两次实测的路径，确认修复后每一步都对。
     *
     * 模拟 App 层的状态（lastKnown / lastSeenReported / pending）按 Effect 逐轮推进。
     */
    @Test
    fun userReportedScenarioEndToEnd() {
        var lastKnown = AirTemperature.DEFAULT
        var lastSeen: Int? = null
        var pending: Int? = null

        /** 一轮车况回报。 */
        fun poll(reported: Int?) {
            if (reported != null && reported == pending) pending = null
            if (AirTemperature.shouldAdoptReported(reported, pending, lastSeen)) {
                lastKnown = reported!!
            }
            if (reported != null) lastSeen = reported
        }
        fun shown() = AirTemperature.display(pending, lastKnown)

        // ===== 场景 1：关空调要保留温度 =====
        // 用户在车机上把空调设成 30℃（App 开着、空调运行中）
        poll(reported = 30)
        assertEquals(30, shown())

        // 在 App 里关闭空调 → 应保留 30，而不是跳回 24
        poll(reported = 30)
        assertEquals(30, shown())

        // ===== 场景 2：设 26 再开机，不该闪 24 =====
        // 车端此时是 24（模拟用户重新设回 24 的车）
        poll(reported = 24)
        assertEquals(24, shown())

        // 用户关机态把温度调到 26（不下发）
        lastKnown = 26
        assertEquals(26, shown())

        // 点开启：立刻压上 pending=26 → 界面必须马上是 26
        pending = 26
        assertEquals(26, shown())

        // 车端还没执行完，快照仍报 24 → 不能打回 24
        poll(reported = 24)
        assertEquals(26, shown())

        // 车端执行完成、回报 26 → pending 清掉，显示仍是 26（不闪）
        poll(reported = 26)
        assertEquals(26, shown())
        assertEquals(null, pending)

        // ===== 场景 3：之后车机上改温度，App 仍要跟随 =====
        poll(reported = 28)
        assertEquals(28, shown())
    }
}
