package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 状态变化检测。
 *
 * 重点验证：不该通知的场景绝不通知，避免骚扰。
 */
class AlertDetectorTest {

    private fun snap(
        charging: Boolean? = false,
        gun: Boolean? = false,
        tyreWarning: Boolean? = false,
        tyreAlarms: List<Boolean?> = List(4) { false },
        battery: Int? = 72,
        online: Boolean? = true,
        doorLocked: Boolean? = true,
        windowsClosed: Boolean? = true,
    ) = VehicleSnapshot(
        dataTime = "2026-12-09 10:00:00",
        online = online,
        batteryPercent = battery,
        rangeKm = 131,
        rangeCltcKm = 221,
        odometerKm = 12759.0,
        doorLocked = doorLocked,
        doorsClosed = true,
        windowsClosed = windowsClosed,
        airOn = false,
        charging = charging,
        chargeGunPlugged = gun,
        batteryTemperature = 17.0,
        tyreWarning = tyreWarning,
        tyreAlarms = tyreAlarms,
        parking = true,
        hoodClosed = true,
        hasSunroof = false,
    )

    @Test
    fun firstLoadProducesNoAlerts() {
        // 首次加载不能弹一堆历史状态通知
        assertTrue(AlertDetector.diff(null, snap(charging = true, gun = true)).isEmpty())
    }

    @Test
    fun noChangeProducesNoAlerts() {
        assertTrue(AlertDetector.diff(snap(), snap()).isEmpty())
    }

    @Test
    fun chargeStartedAndCompleted() {
        val started = AlertDetector.diff(snap(charging = false), snap(charging = true))
        assertEquals(1, started.size)
        assertEquals(AlertKind.CHARGE_STARTED, started[0].kind)

        val completed = AlertDetector.diff(snap(charging = true), snap(charging = false))
        assertEquals(AlertKind.CHARGE_COMPLETED, completed[0].kind)
    }

    @Test
    fun chargeGunPlugAndUnplug() {
        val plugged = AlertDetector.diff(snap(gun = false), snap(gun = true))
        assertEquals(AlertKind.CHARGE_GUN_PLUGGED, plugged[0].kind)

        val removed = AlertDetector.diff(snap(gun = true), snap(gun = false))
        assertEquals(AlertKind.CHARGE_GUN_REMOVED, removed[0].kind)
    }

    @Test
    fun tyreWarningOnlyOnTransition() {
        // 正常 → 告警：通知
        val on = AlertDetector.diff(
            snap(tyreWarning = false),
            snap(tyreWarning = true, tyreAlarms = listOf(false, false, true, false)),
        )
        assertEquals(AlertKind.TYRE_WARNING, on[0].kind)
        assertTrue(on[0].detail.contains("左后"), "应指出具体是哪个轮子")

        // 告警 → 告警：不重复通知
        assertTrue(
            AlertDetector.diff(
                snap(tyreWarning = true, tyreAlarms = listOf(false, false, true, false)),
                snap(tyreWarning = true, tyreAlarms = listOf(false, false, true, false)),
            ).isEmpty()
        )

        // 告警 → 正常：恢复通知
        val off = AlertDetector.diff(
            snap(tyreWarning = true, tyreAlarms = listOf(false, false, true, false)),
            snap(tyreWarning = false),
        )
        assertEquals(AlertKind.TYRE_RECOVERED, off[0].kind)
    }

    @Test
    fun lowBatteryOnlyWhenCrossingThreshold() {
        // 25% → 18%：跨过 20% 阈值，通知
        val cross = AlertDetector.diff(snap(battery = 25), snap(battery = 18))
        assertEquals(AlertKind.LOW_BATTERY, cross[0].kind)

        // 18% → 15%：已在阈值下，不重复通知
        assertTrue(AlertDetector.diff(snap(battery = 18), snap(battery = 15)).isEmpty())

        // 18% → 30%：回升不通知
        assertTrue(AlertDetector.diff(snap(battery = 18), snap(battery = 30)).isEmpty())
    }

    @Test
    fun onlineOfflineTransition() {
        val off = AlertDetector.diff(snap(online = true), snap(online = false))
        assertEquals(AlertKind.OFFLINE, off[0].kind)

        val on = AlertDetector.diff(snap(online = false), snap(online = true))
        assertEquals(AlertKind.ONLINE, on[0].kind)
    }

    @Test
    fun nullStatesDoNotTrigger() {
        // 未知值不应被当成「变化」
        val a = AlertDetector.diff(snap(charging = false), snap(charging = null))
        assertTrue(a.isEmpty(), "变为未知不应通知")

        val b = AlertDetector.diff(snap(charging = null), snap(charging = true))
        assertTrue(b.isEmpty(), "从未知变为已知不应通知")
    }

    @Test
    fun multipleChangesReportedTogether() {
        val alerts = AlertDetector.diff(
            snap(charging = false, gun = false, online = true),
            snap(charging = true, gun = true, online = false),
        )
        assertEquals(3, alerts.size)
        val kinds = alerts.map { it.kind }.toSet()
        assertTrue(AlertKind.CHARGE_STARTED in kinds)
        assertTrue(AlertKind.CHARGE_GUN_PLUGGED in kinds)
        assertTrue(AlertKind.OFFLINE in kinds)
    }

    @Test
    fun doorUnlockedAlertsOnlyWhenGoingFromLockedToUnlocked() {
        // 已锁 → 已解锁：这才是需要用物理钥匙或远控之外的方式解锁的情形，
        // 值得提醒（钥匙在口袋里被误触、车停在路边被打开）
        val unlocked = AlertDetector.diff(
            snap(doorLocked = true),
            snap(doorLocked = false),
        )
        assertEquals(1, unlocked.size)
        assertEquals(AlertKind.DOOR_UNLOCKED, unlocked[0].kind)

        // 已解锁 → 已锁：上锁是用户期望的结果，不推通知
        assertTrue(
            AlertDetector.diff(snap(doorLocked = false), snap(doorLocked = true)).isEmpty(),
            "上锁不该通知",
        )

        // 两端已知才算变化：已知 → 未知、未知 → 已知都不能算解锁
        assertTrue(
            AlertDetector.diff(snap(doorLocked = true), snap(doorLocked = null)).isEmpty(),
            "变为未知不应通知",
        )
        assertTrue(
            AlertDetector.diff(snap(doorLocked = null), snap(doorLocked = false)).isEmpty(),
            "从未知变为已知不应通知（可能是首次拿到数据）",
        )
    }

    @Test
    fun windowOpenedAlertsOnlyWhenLeavingAllClosed() {
        // 全关 → 未全关：可能是钥匙长按降窗，值得提醒
        val opened = AlertDetector.diff(
            snap(windowsClosed = true),
            snap(windowsClosed = false),
        )
        assertEquals(1, opened.size)
        assertEquals(AlertKind.WINDOW_OPENED, opened[0].kind)

        // 未全关 → 全关：用户主动关窗，不推通知
        assertTrue(
            AlertDetector.diff(snap(windowsClosed = false), snap(windowsClosed = true)).isEmpty(),
            "关窗不该通知",
        )

        // 未知不参与判断
        assertTrue(
            AlertDetector.diff(snap(windowsClosed = true), snap(windowsClosed = null)).isEmpty()
        )
    }

    @Test
    fun lockAndWindowChangesReportedTogether() {
        // 用户用钥匙一次操作既解锁又降窗：两条通知都该到
        val alerts = AlertDetector.diff(
            snap(doorLocked = true, windowsClosed = true),
            snap(doorLocked = false, windowsClosed = false),
        )
        assertEquals(2, alerts.size)
        val kinds = alerts.map { it.kind }.toSet()
        assertTrue(AlertKind.DOOR_UNLOCKED in kinds)
        assertTrue(AlertKind.WINDOW_OPENED in kinds)
    }
}
