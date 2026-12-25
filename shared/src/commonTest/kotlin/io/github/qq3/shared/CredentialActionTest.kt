package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 需要控制凭证的动作（寻车）。
 *
 * 下发路径已于 2026-12-13 实车验证（不带凭证 `A08980`，带凭证受理并执行）。
 * 这里覆盖纯逻辑：哪些动作需要凭证、充电启停为何不在其中。
 */
class CredentialActionTest {

    @Test
    fun onlyFindCarRequiresCredential() {
        // 既有 7 个动作不需要控制密码——它们一直能直接下发，不能被误伤
        val noCredential = listOf(
            ControlAction.LOCK, ControlAction.UNLOCK,
            ControlAction.WINDOW_CLOSE, ControlAction.WINDOW_VENT, ControlAction.WINDOW_OPEN,
            ControlAction.AIR_ON, ControlAction.AIR_OFF,
            // 后备箱/前备箱先不带密码直接下发；实车返回 A08980 再改为凭证动作
            ControlAction.TRUNK_OPEN, ControlAction.TRUNK_CLOSE,
            ControlAction.FRUNK_OPEN, ControlAction.FRUNK_CLOSE,
        )
        for (a in noCredential) assertFalse(a.requiresCredential, "${a.label} 不应要求控制密码")

        assertEquals(
            setOf(ControlAction.FIND_CAR),
            ControlAction.entries.filter { it.requiresCredential }.toSet(),
        )
    }

    @Test
    fun credentialActionDoesNotStackASecondConfirmDialog() {
        // 每次都要输密码，密码框本身就是二次确认；再叠一层确认框只是多一次点击
        assertFalse(ControlAction.FIND_CAR.requiresConfirm)
    }

    @Test
    fun chargeStartStopIsNotAnAction() {
        // 2026-12-13 实测：带同一个有效凭证，充电启停仍被 A08980 拒绝。
        // 一个点了必然失败、还要先输密码的按钮只会让人以为密码错了，所以不进界面。
        // 这条断言是为了在有人想「顺手加回来」时提醒他先看 ControlAction 的类注释。
        val names = ControlAction.entries.map { it.name }
        assertFalse("CHARGE_START" in names, "充电启停带有效凭证仍被拒，不应作为动作暴露")
        assertFalse("CHARGE_STOP" in names, "充电启停带有效凭证仍被拒，不应作为动作暴露")
    }

    @Test
    fun findCarHasNoStateAndNoWindowTarget() {
        // 寻车是一次性触发，没有「当前状态」：不该有窗口档位之类的目标状态
        assertEquals(null, ControlAction.FIND_CAR.windowTargetMode)
    }

    @Test
    fun trunkActionsConfirmAndDoNotUseCredentialYet() {
        // 四个动作都是物理动作，必须二次确认；当前按「先不带密码」实现
        val trunkActions = listOf(
            ControlAction.TRUNK_OPEN, ControlAction.TRUNK_CLOSE,
            ControlAction.FRUNK_OPEN, ControlAction.FRUNK_CLOSE,
        )
        for (a in trunkActions) {
            assertTrue(a.requiresConfirm, "${a.label} 应二次确认")
            assertFalse(a.requiresCredential, "${a.label} 暂不走控制密码")
        }
        assertEquals("trunk_open", ControlAction.TRUNK_OPEN.wire)
        assertEquals("trunk_close", ControlAction.TRUNK_CLOSE.wire)
        assertEquals("frunk_open", ControlAction.FRUNK_OPEN.wire)
        assertEquals("frunk_close", ControlAction.FRUNK_CLOSE.wire)
    }

    @Test
    fun wireNamesAreUniqueAndStable() {
        // wire 是对外标识（票据 action、日志），不能重复，也不能悄悄改掉
        val wires = ControlAction.entries.map { it.wire }
        assertEquals(wires.size, wires.toSet().size, "wire 不能重复")
        assertEquals("find_car", ControlAction.FIND_CAR.wire)
        assertTrue(ControlAction.fromWire("find_car") === ControlAction.FIND_CAR)
    }
}
