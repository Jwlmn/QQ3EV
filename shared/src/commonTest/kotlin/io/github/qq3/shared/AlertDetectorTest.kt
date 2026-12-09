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
    ) = VehicleSnapshot(
        dataTime = "2026-12-09 10:00:00",
        online = online,
        batteryPercent = battery,
        rangeKm = 131,
        rangeCltcKm = 221,
        odometerKm = 12759.0,
        doorLocked = true,
        doorsClosed = true,
        windowsClosed = true,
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
}
