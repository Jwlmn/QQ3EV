package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 车况解析测试。
 *
 * 全部用例基于 2026-12-09 真实 QQ3（VIN ****4447）的实测返回，
 * 重点是**哨兵值不能当成真实读数**——这是最容易出错的地方。
 */
class VehicleSnapshotTest {

    private fun realRaw(): Map<String, Any?> = mapOf(
        "time" to "2026-12-09 08:46:46",
        "online" to "0",
        "electricitySurplus" to "72",
        "comprehensiveMileage" to "131",
        "comprehensiveMileageCltc" to "221",
        "odometer" to "12759.0",
        "doorLock" to "0",
        "airState" to "1",
        "hood" to "0",
        "chargingGun" to "0",
        "fastChargingGunState" to "0",
        "chargingFlag" to "3",
        "batteryTemperature" to "17.0",
        "parkingState" to "1",
        "frontLeftDoor" to "0", "frontRightDoor" to "0",
        "backLeftDoor" to "0", "backRightDoor" to "0",
        "frontLeftWindowState" to "2", "frontRightWindowState" to "2",
        "backLeftWindowState" to "2", "backRightWindowState" to "2",
        "lFrontTyreLowCall" to "0", "rFrontTyreLowCall" to "0",
        "lBackTyreLowCall" to "0", "rBackTyreLowCall" to "0",
        "sunroofState" to "255",
        "remainingCharge" to "65535",
        "rAreaTemp" to "65535",
    )

    @Test
    fun parsesRealSnapshot() {
        val s = VehicleSnapshot.fromRaw(realRaw())
        assertEquals("2026-12-09 08:46:46", s.dataTime)
        assertFalse(s.online!!, "online=0 应解析为 false")
        assertEquals(72, s.batteryPercent)
        assertEquals(131, s.rangeKm)
        assertEquals(221, s.rangeCltcKm)
        assertEquals(12759.0, s.odometerKm)
        assertTrue(s.doorLocked!!, "doorLock=0 表示已锁")
        assertFalse(s.airOn!!, "airState=1 表示空调关闭")
        assertTrue(s.hoodClosed!!)
        assertFalse(s.chargeGunPlugged!!)
        assertEquals(17.0, s.batteryTemperature)
        assertTrue(s.parking!!)
    }

    @Test
    fun sunroofSentinelMeansNoSunroof() {
        // QQ3 实测 sunroofState=255，表示该车无天窗
        assertFalse(VehicleSnapshot.fromRaw(realRaw()).hasSunroof)
        // 有真实档位时才算有天窗
        assertTrue(
            VehicleSnapshot.fromRaw(realRaw() + ("sunroofState" to "1")).hasSunroof
        )
    }

    @Test
    fun batteryTemperatureIsStaleWhileHighVoltageAsleep() {
        // 2026-12-26 实测：休眠时（totalVoltage=0）温度停在上次唤醒的旧值
        val asleep = VehicleSnapshot.fromRaw(realRaw() + mapOf("totalVoltage" to "0.0"))
        assertEquals(17.0, asleep.batteryTemperature, "上报原值保留")
        assertNull(asleep.currentBatteryTemperature, "高压休眠时温度是旧值，不应当作当前值")

        // 开空调唤醒后：电压有读数，同一份快照里的温度才是当前的
        val awake = VehicleSnapshot.fromRaw(realRaw() + mapOf("totalVoltage" to "298.6"))
        assertEquals(17.0, awake.currentBatteryTemperature)

        // 温度字段本身缺失或为哨兵值时同样没有当前温度
        assertNull(
            VehicleSnapshot.fromRaw(
                realRaw() + mapOf("totalVoltage" to "298.6", "batteryTemperature" to "65535")
            ).currentBatteryTemperature
        )
    }

    @Test
    fun sentinelValuesAreNotReadings() {
        val raw = realRaw() + mapOf(
            "remainingCharge" to "65535",
            "rAreaTemp" to "65535",
            "sunroofState" to "255",
        )
        val s = VehicleSnapshot.fromRaw(raw)
        // 这些字段本就不在快照里，但确认哨兵不会被误当作数值输出
        assertFalse(s.hasSunroof)
    }

    @Test
    fun missingFieldsStayNull() {
        val s = VehicleSnapshot.fromRaw(emptyMap())
        assertNull(s.batteryPercent)
        assertNull(s.rangeKm)
        assertNull(s.odometerKm)
        assertNull(s.doorLocked)
        assertNull(s.airOn)
        assertNull(s.online)
        assertNull(s.dataTime)
    }

    @Test
    fun partialDoorDataYieldsNullNotGuess() {
        // 只有部分车门字段 → 不能推断"全关"
        val raw = realRaw() - "backRightDoor"
        assertNull(VehicleSnapshot.fromRaw(raw).doorsClosed)
    }

    @Test
    fun openDoorIsDetected() {
        val raw = realRaw() + ("backLeftDoor" to "1")
        assertFalse(VehicleSnapshot.fromRaw(raw).doorsClosed!!)
    }

    @Test
    fun tyreWarningDetected() {
        val raw = realRaw() + ("lFrontTyreLowCall" to "1")
        assertTrue(VehicleSnapshot.fromRaw(raw).tyreWarning!!)
        assertFalse(VehicleSnapshot.fromRaw(realRaw()).tyreWarning!!)
    }

    @Test
    fun batteryZeroIsValidReading() {
        // 0% 是有效值，不能因为"看起来像空"就当未知
        val raw = realRaw() + ("electricitySurplus" to "0")
        assertEquals(0, VehicleSnapshot.fromRaw(raw).batteryPercent)
    }

    @Test
    fun chargingStateMapping() {
        // chargingFlag: 3=未充电, 0=未充电
        assertFalse(VehicleSnapshot.fromRaw(realRaw()).charging!!)
        assertTrue(
            VehicleSnapshot.fromRaw(realRaw() + ("chargingFlag" to "1")).charging!!
        )
    }
}

/**
 * 车况新鲜度计算。
 *
 * 这段逻辑涉及日历算术，容易出错，单独覆盖。
 */
class SnapshotFreshnessTest {

    private fun snapshot(time: String?) = VehicleSnapshot.fromRaw(
        mapOf("time" to time, "electricitySurplus" to "72")
    )

    @Test
    fun computesMinutesSinceUpdate() {
        val s = snapshot("2026-12-09 08:46:46")
        // 服务端下发的是本地墙上时间；显式传偏移，让这条测试与运行机器的时区无关。
        val offset = 8 * 3600 // UTC+8
        // 同一时刻 → 0 分钟（把本地墙上时间换算成真实 epoch）
        val same = (epochSeconds(2026, 12, 9, 8, 46, 46) - offset) * 1000
        assertEquals(0, s.minutesSinceUpdate(same, offset))
        // 107 分钟后
        val later = same + 107 * 60_000L
        assertEquals(107, s.minutesSinceUpdate(later, offset))
    }

    @Test
    fun timezoneOffsetIsAppliedToServerWallClock() {
        // 回归测试（2026-12-10）：修复前 epochSeconds 把服务端本地时间当 UTC，
        // 在 UTC+8 下 now - ts 恒为负 → 被 clamp 成 0 → 时效提示永远不显示。
        // 这里钉住「同一墙上时间 + 正确偏移 = 0 分钟」，以及真实间隔能被算出来。
        val s = snapshot("2026-12-10 07:52:54")
        val offset = 8 * 3600
        val serverEpochMillis = (epochSeconds(2026, 12, 10, 7, 52, 54) - offset) * 1000

        // 53 分钟后的「现在」
        val now = serverEpochMillis + 53 * 60_000L
        assertEquals(53, s.minutesSinceUpdate(now, offset))

        // 同样的 now，如果误按 UTC 解释服务端时间，结果会是负数被 clamp 成 0。
        // 用「偏移=0」模拟那个错误假设，确认它确实算出 0（即旧行为）。
        assertEquals(0, s.minutesSinceUpdate(now, 0))
    }

    @Test
    fun futureTimestampClampsToZero() {
        val s = snapshot("2026-12-09 08:46:46")
        val offset = 8 * 3600
        val earlier = (epochSeconds(2026, 12, 9, 8, 0, 0) - offset) * 1000
        // 本机时间早于服务端 → 不应出现负数
        assertEquals(0, s.minutesSinceUpdate(earlier, offset))
    }

    @Test
    fun invalidTimeReturnsNull() {
        assertNull(snapshot(null).minutesSinceUpdate(System.currentTimeMillis()))
        assertNull(snapshot("").minutesSinceUpdate(System.currentTimeMillis()))
        assertNull(snapshot("not-a-date").minutesSinceUpdate(System.currentTimeMillis()))
    }

    @Test
    fun epochSecondsMatchesKnownValue() {
        // 1970-01-01 00:00:00 → 0
        assertEquals(0L, epochSeconds(1970, 1, 1, 0, 0, 0))
        // 2000-01-01 00:00:00 UTC → 946684800
        assertEquals(946684800L, epochSeconds(2000, 1, 1, 0, 0, 0))
        // 闰年 2024-02-29 → 应能正常解析
        val leap = epochSeconds(2024, 2, 29, 0, 0, 0)
        val next = epochSeconds(2024, 3, 1, 0, 0, 0)
        assertEquals(86400L, next - leap, "闰年 2/29 到 3/1 应恰好一天")
    }
}

/**
 * 四轮独立胎压状态。
 *
 * QQ3 只上报 *TyreLowCall 告警标志，没有 bar 数值。
 * 顺序必须与 UI 的轮位一致：左前 / 右前 / 左后 / 右后。
 */
class TyreAlarmTest {

    private fun raw(vararg alarms: String?): Map<String, Any?> = buildMap {
        put("electricitySurplus", "72")
        val keys = listOf("lFrontTyreLowCall", "rFrontTyreLowCall", "lBackTyreLowCall", "rBackTyreLowCall")
        keys.forEachIndexed { i, k -> alarms.getOrNull(i)?.let { put(k, it) } }
    }

    @Test
    fun allNormal() {
        val s = VehicleSnapshot.fromRaw(raw("0", "0", "0", "0"))
        assertEquals(listOf(false, false, false, false), s.tyreAlarms)
        assertEquals(false, s.tyreWarning)
    }

    @Test
    fun singleWheelWarning() {
        // 仅左后告警
        val s = VehicleSnapshot.fromRaw(raw("0", "0", "1", "0"))
        assertEquals(listOf(false, false, true, false), s.tyreAlarms)
        assertEquals(true, s.tyreWarning)
    }

    @Test
    fun missingFieldIsUnknownNotNormal() {
        // 右前缺失 → 该轮为 null，绝不能当成"正常"
        val s = VehicleSnapshot.fromRaw(raw("0", null, "0", "0"))
        assertEquals(false, s.tyreAlarms[0])
        assertNull(s.tyreAlarms[1])
        assertEquals(false, s.tyreAlarms[2])
        // 有一轮未知时，汇总也为未知
        assertNull(s.tyreWarning)
    }

    @Test
    fun orderMatchesUiWheelPosition() {
        // 四个轮子各自的独立值不应被混淆
        val s = VehicleSnapshot.fromRaw(raw("1", "0", "0", "1"))
        assertEquals(listOf(true, false, false, true), s.tyreAlarms)
    }
}

/**
 * 最后在线时间展示。
 *
 * 语义：dataTime 是车辆最后一次上报时刻，车辆离线时停在该时刻，
 * 等价于「最后在线时间」。在线时不展示（就是现在）。
 */
class LastSeenTest {

    private fun snap(time: String?) = VehicleSnapshot.fromRaw(
        mapOf("time" to time, "electricitySurplus" to "72")
    )

    /** 测试固定用 UTC+8，避免结果随运行机器的时区漂移。 */
    private val OFFSET = 8 * 3600

    /**
     * 把「本地墙上时间」换算成真实 epoch 毫秒。
     *
     * 服务端 `time` 是本地墙上时间，[epochSeconds] 按 UTC 解释它，
     * 所以要减掉时区偏移才是同一时刻的真实 epoch。
     */
    private fun baseMillis(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int) =
        (epochSeconds(y, mo, d, h, mi, s) - OFFSET) * 1000L

    @Test
    fun underOneMinuteIsNotAmbiguous() {
        // 离线场景下不能说「刚刚」——会与「离线」冲突，需给出具体分钟
        val s = snap("2026-12-09 11:30:00")
        val now = baseMillis(2026, 12, 9, 11, 30, 20)  // 20 秒后
        assertEquals("不到 1 分钟前", s.lastSeenRelative(now, OFFSET))
    }

    @Test
    fun minutesAgo() {
        val s = snap("2026-12-09 11:00:00")
        val now = baseMillis(2026, 12, 9, 11, 25, 0)
        assertEquals("25 分钟前", s.lastSeenRelative(now, OFFSET))
    }

    @Test
    fun hoursAgo() {
        val s = snap("2026-12-09 08:46:00")
        val now = baseMillis(2026, 12, 9, 11, 0, 0)
        assertEquals("2 小时前", s.lastSeenRelative(now, OFFSET))
    }

    @Test
    fun daysAgo() {
        val s = snap("2026-12-07 10:00:00")
        val now = baseMillis(2026, 12, 9, 11, 0, 0)
        assertEquals("2 天前", s.lastSeenRelative(now, OFFSET))
    }

    @Test
    fun absoluteFormat() {
        assertEquals("12-09 08:46", snap("2026-12-09 08:46:23").lastSeenAbsolute())
        // 单位数月份/日期/时间要补零
        assertEquals("01-05 07:03", snap("2026-01-05 07:03:00").lastSeenAbsolute())
    }

    @Test
    fun unknownTimeReturnsNull() {
        assertNull(snap(null).lastSeenRelative(System.currentTimeMillis()))
        assertNull(snap(null).lastSeenAbsolute())
        assertNull(snap("bad").lastSeenRelative(System.currentTimeMillis()))
        assertNull(snap("bad").lastSeenAbsolute())
    }

    @Test
    fun futureTimeClampsToZero() {
        val s = snap("2026-12-09 12:00:00")
        val now = baseMillis(2026, 12, 9, 11, 0, 0)  // 本机时间早于服务端
        assertEquals("不到 1 分钟前", s.lastSeenRelative(now, OFFSET))
    }
}

/**
 * 充电功率与剩余时间解析。
 *
 * 这两个字段的单位在 SDK 文档、六端实现与测试向量里都**没有登记**，
 * 当前实现基于「电压 V × 电流 A」与「remainingCharge 为分钟」的假设。
 * 因此测试重点不是「算得准」，而是**假设不成立时必须返回 null**——
 * 宁可界面显示「—」，也不能显示一个差十倍或离谱的数字。
 */
class ChargeMetricsTest {

    private fun raw(vararg pairs: Pair<String, Any?>): Map<String, Any?> =
        mapOf("electricitySurplus" to "72") + pairs.toMap()

    @Test
    fun powerComesFromInstRegenPower() {
        // 2026-12-10 直流快充实测：instRegenPower=24.4，桩端约 25kW
        val s = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "1", "instRegenPower" to "24.4")
        )
        assertEquals(24.4, s.chargePowerKw)
    }

    @Test
    fun powerIgnoresVoltageTimesCurrent() {
        // 同一时刻实测 306.1V × (−59.3A) ≈ −18.2kW，是电池端净功率且带负号，
        // 不能当作充电功率——只有电压电流、没有 instRegenPower 时必须是 null
        val s = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "1", "totalVoltage" to "306.1", "totalCurrent" to "-59.3")
        )
        assertNull(s.chargePowerKw, "不再用电压×电流推算功率")
    }

    @Test
    fun powerRequiresCharging() {
        // 行驶中动能回收也会让 instRegenPower 为正，未充电时不显示
        assertNull(
            VehicleSnapshot.fromRaw(
                raw("chargingFlag" to "0", "instRegenPower" to "12.0")
            ).chargePowerKw
        )
        assertNull(
            VehicleSnapshot.fromRaw(
                raw("chargingFlag" to "3", "instRegenPower" to "12.0")
            ).chargePowerKw,
            "chargingFlag=3 是未插枪",
        )
    }

    @Test
    fun powerRejectsImplausibleValue() {
        assertNull(
            VehicleSnapshot.fromRaw(
                raw("chargingFlag" to "1", "instRegenPower" to "900")
            ).chargePowerKw,
            "超过 250kW 视为异常，不显示",
        )
        assertNull(
            VehicleSnapshot.fromRaw(
                raw("chargingFlag" to "1", "instRegenPower" to "-18.2")
            ).chargePowerKw,
            "负值不是充入功率",
        )
    }

    @Test
    fun powerSentinelIsNotRead() {
        assertNull(
            VehicleSnapshot.fromRaw(
                raw("chargingFlag" to "1", "instRegenPower" to "65535")
            ).chargePowerKw
        )
    }

    @Test
    fun remainingChargeSentinelIsNotRead() {
        // 实测样本 remainingCharge=65535 是 uint16 无效哨兵
        assertNull(
            VehicleSnapshot.fromRaw(raw("remainingCharge" to "65535")).chargeRemainMinutes
        )
        assertNull(
            VehicleSnapshot.fromRaw(raw("remainingCharge" to "255")).chargeRemainMinutes
        )
    }

    @Test
    fun remainingChargeZeroIsNotRead() {
        // 0 分钟没有意义，且未充电时常见；不显示
        assertNull(
            VehicleSnapshot.fromRaw(raw("remainingCharge" to "0")).chargeRemainMinutes
        )
    }

    @Test
    fun remainingChargeBeyondOneDayRejected() {
        // 超过 24 小时说明单位不是分钟（很可能是秒），此时不显示而不是瞎换算
        assertNull(
            VehicleSnapshot.fromRaw(raw("remainingCharge" to "7200")).chargeRemainMinutes
        )
        // 恰好 24 小时仍在区间内
        assertEquals(
            1440,
            VehicleSnapshot.fromRaw(raw("remainingCharge" to "1440")).chargeRemainMinutes,
        )
    }

    @Test
    fun remainingChargeNormalValue() {
        assertEquals(
            130,
            VehicleSnapshot.fromRaw(raw("remainingCharge" to "130")).chargeRemainMinutes,
        )
    }

    @Test
    fun batteryPowerIsVoltageTimesCurrent() {
        // 快充实测：306.1 V × −59.3 A ≈ −18.2 kW（上报口径负=充电）
        val charging = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "1", "totalVoltage" to "306.1", "totalCurrent" to "-59.3")
        )
        assertEquals(306.1 * -59.3 / 1000, charging.batteryPowerKw!!, 1e-9)

        // 停车开空调实测：298.6 V × 4.5 A ≈ 1.3 kW（正=放电），未充电同样可算
        val idle = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "3", "totalVoltage" to "298.6", "totalCurrent" to "4.5")
        )
        assertEquals(298.6 * 4.5 / 1000, idle.batteryPowerKw!!, 1e-9)
    }

    @Test
    fun batteryPowerNeedsBothReadings() {
        // 休眠时电压电流为 0（无读数）→ 功率同样无读数，不能显示成「0 kW」
        val slept = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "3", "totalVoltage" to "0.0", "totalCurrent" to "0.0")
        )
        assertNull(slept.batteryPowerKw)
        // 只有电压没有电流也不算
        assertNull(
            VehicleSnapshot.fromRaw(
                raw("totalVoltage" to "298.6", "totalCurrent" to "65535")
            ).batteryPowerKw
        )
    }

    @Test
    fun fastChargeRemainParsedSeparately() {
        val s = VehicleSnapshot.fromRaw(raw("remainingFastCharge" to "45"))
        assertEquals(45, s.fastChargeRemainMinutes)
        assertNull(s.chargeRemainMinutes)
    }

    // ---- 电池电压 / 电流（电池端读数，任意状态可读） ----

    @Test
    fun batteryVoltageAndCurrentReadWhenHighVoltageIsActive() {
        // 2026-12-12 停车开空调实测（chargingFlag=3，未充电）：高压系统上电，
        // 电池在输出 → 电压电流都有读数，与是否充电无关
        val s = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "3", "totalVoltage" to "298.6", "totalCurrent" to "4.5")
        )
        assertEquals(298.6, s.batteryVoltage)
        assertEquals(4.5, s.batteryCurrent)
    }

    @Test
    fun batteryVoltageAndCurrentZeroMeansNoReading() {
        // 2026-12-12 停车未上电实测：两者都是 0.0，是高压系统休眠的无读数状态，
        // 不能显示成「0 V / 0 A」
        val s = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "3", "totalVoltage" to "0.0", "totalCurrent" to "0.0")
        )
        assertNull(s.batteryVoltage)
        assertNull(s.batteryCurrent, "未上电时的 0 是无读数，不是真实电流")
    }

    @Test
    fun batteryCurrentKeepsReportedSign() {
        // 直流快充实测 −59.3：充电为负；开空调实测 +4.5：放电为正。原样保留
        val charging = VehicleSnapshot.fromRaw(
            raw("chargingFlag" to "1", "totalVoltage" to "306.1", "totalCurrent" to "-59.3")
        )
        assertEquals(-59.3, charging.batteryCurrent, "不翻转符号、不取绝对值")
    }

    @Test
    fun batteryVoltageAndCurrentRejectSentinelAndOutOfRange() {
        assertNull(VehicleSnapshot.fromRaw(raw("totalVoltage" to "65535")).batteryVoltage)
        assertNull(VehicleSnapshot.fromRaw(raw("totalVoltage" to "0")).batteryVoltage)
        assertNull(VehicleSnapshot.fromRaw(raw("totalVoltage" to "-5")).batteryVoltage)
        assertNull(VehicleSnapshot.fromRaw(raw("totalCurrent" to "65535")).batteryCurrent)
        assertNull(VehicleSnapshot.fromRaw(raw("totalCurrent" to "5000")).batteryCurrent)
    }

    @Test
    fun missingChargeFieldsStayNull() {
        val s = VehicleSnapshot.fromRaw(raw())
        assertNull(s.chargePowerKw)
        assertNull(s.chargeRemainMinutes)
        assertNull(s.fastChargeRemainMinutes)
        assertNull(s.fastCharging)
        assertNull(s.appointmentCharging)
        assertNull(s.batteryVoltage)
        assertNull(s.batteryCurrent)
        assertNull(s.batteryPowerKw)
    }

    @Test
    fun fastChargingStateKnownValues() {
        // 实测：直流快充中=3，未插枪=0
        assertEquals(
            true,
            VehicleSnapshot.fromRaw(raw("fastChargingState" to "3")).fastCharging,
        )
        assertEquals(
            false,
            VehicleSnapshot.fromRaw(raw("fastChargingState" to "0")).fastCharging,
        )
    }

    @Test
    fun fastChargingStateUnknownValueStaysNull() {
        // 只验证过 0 与 3；其他值不猜成 true
        assertNull(VehicleSnapshot.fromRaw(raw("fastChargingState" to "1")).fastCharging)
        assertNull(VehicleSnapshot.fromRaw(raw("fastChargingState" to "7")).fastCharging)
    }

    @Test
    fun fastChargeGunCountsAsPlugged() {
        // 本次 bug 根因：直流快充时 chargingGun=0、fastChargingGunState=1
        val s = VehicleSnapshot.fromRaw(
            raw("chargingGun" to "0", "fastChargingGunState" to "1", "chargingFlag" to "1")
        )
        assertTrue(s.chargeGunPlugged!!, "快充枪已插必须算已插")
    }

    @Test
    fun slowChargeGunCountsAsPlugged() {
        val s = VehicleSnapshot.fromRaw(raw("chargingGun" to "1", "fastChargingGunState" to "0"))
        assertTrue(s.chargeGunPlugged!!)
    }

    @Test
    fun bothGunsUnpluggedIsFalse() {
        val s = VehicleSnapshot.fromRaw(raw("chargingGun" to "0", "fastChargingGunState" to "0"))
        assertFalse(s.chargeGunPlugged!!)
    }

    @Test
    fun gunUnknownWhenBothFieldsMissing() {
        assertNull(VehicleSnapshot.fromRaw(raw()).chargeGunPlugged)
        // 只有一个字段且为 0 时，仍可判定未插
        assertFalse(
            VehicleSnapshot.fromRaw(raw("chargingGun" to "0")).chargeGunPlugged!!
        )
    }
}

/**
 * 四门车窗档位派生。
 *
 * 全部用例基于 **2026-12-11 实车逐值核实**（VIN ****4447）：
 * 在车边依次手动点关窗 / 留缝 / 开窗，读 `/asd/v1/rt/data` 的四门
 * `*WindowState`。实测 2=全关、1=留缝、3=全开。
 *
 * 这套用例的作用是钉住三件事，任何一条被改坏都会让控制页按钮点错：
 * 1. 留缝是独立档位，不能与全开混为一谈（这是用户反馈的原始 bug）
 * 2. 动作过程中的四窗不一致必须判过渡，不能取多数
 * 3. 未核实的码（含 0）不能猜
 */
class WindowModeTest {

    private fun snap(
        fl: String? = "2", fr: String? = "2", bl: String? = "2", br: String? = "2",
    ): VehicleSnapshot {
        val raw = buildMap<String, Any?> {
            put("electricitySurplus", "72")
            fl?.let { put("frontLeftWindowState", it) }
            fr?.let { put("frontRightWindowState", it) }
            bl?.let { put("backLeftWindowState", it) }
            br?.let { put("backRightWindowState", it) }
        }
        return VehicleSnapshot.fromRaw(raw)
    }

    @Test
    fun allClosedIsClosed() {
        // 实测：关窗后四门全为 2
        assertEquals(WindowMode.Closed, snap().windowMode)
    }

    @Test
    fun allVentIsVent() {
        // 实测：留缝后四门全为 1 —— 这就是本次要修的那个状态
        assertEquals(WindowMode.Vent, snap("1", "1", "1", "1").windowMode)
    }

    @Test
    fun allOpenIsOpen() {
        // 实测：开窗后四门全为 3
        assertEquals(WindowMode.Open, snap("3", "3", "3", "3").windowMode)
    }

    @Test
    fun ventAndOpenAreDistinct() {
        // 回归钉子：留缝与全开必须是两个不同的档位。
        // 若有人把两者合并成「未关闭」，控制页就又会只剩关窗能点亮。
        assertTrue(
            snap("1", "1", "1", "1").windowMode != snap("3", "3", "3", "3").windowMode
        )
    }

    @Test
    fun mixedCodesAreTransition() {
        // 实测中间态：留缝进行中左后先报 3，其余仍是 1。
        // 不能取多数判成留缝，也不能取第一个——那会让按钮乱闪。
        assertEquals(WindowMode.Transition, snap("1", "1", "3", "1").windowMode)
    }

    @Test
    fun mixedIncludingClosedIsTransition() {
        // 关窗进行中：先关到一半的窗报 2，其余还停在别处
        assertEquals(WindowMode.Transition, snap("2", "2", "1", "2").windowMode)
    }

    @Test
    fun missingAnyWindowIsUnknown() {
        // 少一扇就不知道整体档位，不能当全关
        assertEquals(WindowMode.Unknown, snap(bl = null).windowMode)
    }

    @Test
    fun unverifiedCodeIsUnknownNotGuessed() {
        // 0 本轮从未观测到，不允许猜成任何一档
        assertEquals(WindowMode.Unknown, snap("0", "0", "0", "0").windowMode)
        // 也不许因为「看着像关」就当全关
        assertTrue(snap("0", "0", "0", "0").windowMode != WindowMode.Closed)
        // 其他越界码同样未知
        assertEquals(WindowMode.Unknown, snap("9", "9", "9", "9").windowMode)
    }

    @Test
    fun windowsClosedStaysConsistentWithMode() {
        // 两个字段由同一批原始码派生，语义必须自洽：
        // Closed ⇔ windowsClosed==true
        assertTrue(snap().windowsClosed!!)
        assertEquals(WindowMode.Closed, snap().windowMode)

        // 留缝与全开都算「未全关」，但档位不同
        assertFalse(snap("1", "1", "1", "1").windowsClosed!!)
        assertFalse(snap("3", "3", "3", "3").windowsClosed!!)
    }

    @Test
    fun emptyCodesAreUnknown() {
        // 防御：空列表不崩，直接未知
        assertEquals(WindowMode.Unknown, WindowMode.fromCodes(emptyList()))
    }
}
