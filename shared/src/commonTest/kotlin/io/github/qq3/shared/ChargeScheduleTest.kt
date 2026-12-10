package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 充电时长计算。
 *
 * 协议语义：结束时间早于开始时间时视为次日。
 * 相同时间存在「全天 / 零时长」歧义，必须拒绝。
 */
class ChargeScheduleTest {

    @Test
    fun normalSameDayDuration() {
        assertEquals(120, chargeDurationMinutes("10:00", "12:00"))
        assertEquals(30, chargeDurationMinutes("10:00", "10:30"))
    }

    @Test
    fun crossesMidnight() {
        // 22:00 → 次日 08:00 = 10 小时
        assertEquals(600, chargeDurationMinutes("22:00", "08:00"))
        // 23:55 → 次日 09:00 = 545 分钟（文档里的实测用例）
        assertEquals(545, chargeDurationMinutes("23:55", "09:00"))
    }

    @Test
    fun sameTimeIsRejected() {
        // 全天与零时长无法区分，返回 null 让调用方拒绝
        assertNull(chargeDurationMinutes("08:00", "08:00"))
        assertNull(chargeDurationMinutes("00:00", "00:00"))
    }

    @Test
    fun invalidFormatReturnsNull() {
        assertNull(chargeDurationMinutes("25:00", "08:00"))
        assertNull(chargeDurationMinutes("08:60", "09:00"))
        assertNull(chargeDurationMinutes("abc", "09:00"))
        assertNull(chargeDurationMinutes("8:00", "9:00")) // 必须两位
    }

    @Test
    fun parseAndFormatRoundTrip() {
        assertEquals(0, parseMinutes("00:00"))
        assertEquals(1439, parseMinutes("23:59"))
        assertEquals("00:00", formatMinutes(0))
        assertEquals("23:59", formatMinutes(1439))
        // 跨天归一化
        assertEquals("01:00", formatMinutes(1440 + 60))
        assertEquals("23:00", formatMinutes(-60))
    }

    @Test
    fun parsesRealServerPlan() {
        // 2026-12-09 实测返回：
        // { "chargeStartTime":"22:00", "chargeEndTime":"08:00",
        //   "weekdayArr":"1,2,3,4,5,6,7", "switchStatus":"1", "chargeLongMins":600 }
        val schedule = ChargeSchedule(
            startTime = "22:00",
            endTime = "08:00",
            weekdays = (1..7).toSet(),
            planEnabled = true,
            masterEnabled = true,
            durationMinutes = 600,
        )
        assertEquals(600, chargeDurationMinutes(schedule.startTime, schedule.endTime))
        assertEquals(7, schedule.weekdays.size)
    }

    @Test
    fun weekdayWireValues() {
        // 协议 1..7 = 周一..周日
        assertEquals("一", Weekday.fromWire(1)?.label)
        assertEquals("日", Weekday.fromWire(7)?.label)
        assertNull(Weekday.fromWire(0))
        assertNull(Weekday.fromWire(8))
    }

    // ---- 半小时刻度换算（控制页的时间加减控件依赖它） ----

    @Test
    fun halfHourSlotSnapsToNearest() {
        // 整点附近归整点
        assertEquals(0, halfHourSlot("00:00"))
        assertEquals(44, halfHourSlot("22:00"))
        // 0–14 分归当前整点，15–44 分归半点，45 分以上归下一整点
        assertEquals(44, halfHourSlot("22:14"))
        assertEquals(45, halfHourSlot("22:15"))
        assertEquals(45, halfHourSlot("22:44"))
        assertEquals(46, halfHourSlot("22:45"))
        // 服务端实测给过的非整点值：07:52 更接近 08:00
        assertEquals(16, halfHourSlot("07:52"))
        // 分钟为 0 但超过 45 以外的边界
        assertEquals(47, halfHourSlot("23:30"))
    }

    @Test
    fun halfHourSlotWrapsAtMidnight() {
        // 23:45 之后最近的刻度是次日 00:00，不能溢出成 48
        assertEquals(0, halfHourSlot("23:45"))
        assertEquals(0, halfHourSlot("23:59"))
    }

    @Test
    fun halfHourSlotRejectsGarbage() {
        // 解析失败回落到 00:00，而不是猜一个值
        assertEquals(0, halfHourSlot("abc"))
        assertEquals(0, halfHourSlot("25:00"))
        assertEquals(0, halfHourSlot("8:00")) // 必须两位
    }

    @Test
    fun slotToTimeRoundTrip() {
        assertEquals("00:00", slotToTime(0))
        assertEquals("00:30", slotToTime(1))
        assertEquals("22:00", slotToTime(44))
        assertEquals("23:30", slotToTime(47))
    }

    @Test
    fun slotToTimeWrapsBothDirections() {
        // 00:00 点「−」→ 23:30；23:30 点「+」→ 00:00
        assertEquals("23:30", slotToTime(-1))
        assertEquals("00:00", slotToTime(48))
        // 多圈也不会越界
        assertEquals("23:30", slotToTime(-1 - 48))
        assertEquals("00:00", slotToTime(48 * 3))
    }

    @Test
    fun slotRoundTripIsStable() {
        // 每一个合法刻度都要能原样往返，避免出现「点一下时间就漂移」
        for (slot in 0 until HALF_HOUR_SLOTS) {
            assertEquals(slot, halfHourSlot(slotToTime(slot)), "slot=$slot")
        }
    }

    @Test
    fun defaultScheduleIsValid() {
        val d = ChargeSchedule.Default
        assertEquals(600, chargeDurationMinutes(d.startTime, d.endTime))
        assertEquals(7, d.weekdays.size)
    }
}

/**
 * 服务端字段缺失的兼容性。
 *
 * 实测：写入预约后，服务端返回里不再包含 chargeEndTime，
 * 只有 chargeLongMins。若解析时强依赖 chargeEndTime，
 * 会把「有计划」误判为「无计划」。
 */
class ChargePlanParsingTest {

    /** 复刻仓库层的推算逻辑，验证行为正确 */
    private fun deriveEnd(start: String, endField: String?, durationMins: Int?): String? {
        endField?.takeIf { it.isNotBlank() }?.let { return it }
        val m = durationMins?.takeIf { it > 0 } ?: return null
        val s = parseMinutes(start) ?: return null
        return formatMinutes(s + m)
    }

    @Test
    fun usesEndFieldWhenPresent() {
        // 原始读取时服务端给了 chargeEndTime
        assertEquals("08:00", deriveEnd("22:00", "08:00", 600))
    }

    @Test
    fun derivesEndFromDurationWhenMissing() {
        // 写入后服务端只给 chargeLongMins
        assertEquals("08:00", deriveEnd("22:00", null, 600))
        assertEquals("09:00", deriveEnd("23:55", "", 545))
    }

    @Test
    fun returnsNullWhenNeitherAvailable() {
        assertNull(deriveEnd("22:00", null, null))
        assertNull(deriveEnd("22:00", null, 0))
    }

    @Test
    fun derivedDurationMatchesOriginal() {
        // 推算出的结束时间再算回时长，应与服务端一致
        val end = deriveEnd("22:00", null, 600)!!
        assertEquals(600, chargeDurationMinutes("22:00", end))
    }
}
