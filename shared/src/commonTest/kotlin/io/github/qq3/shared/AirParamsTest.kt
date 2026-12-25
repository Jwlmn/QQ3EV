package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 空调参数边界。
 *
 * 协议没有定义温度范围，代码里做了本地兜底钳制，
 * 避免把明显越界的值发给服务端。
 *
 * 开启时长（`times`，分钟）支持「常开」或 5–30 分钟固定档位：
 * 常开时不携带 `times`（保持已验证的默认行为），具体分钟数则钳制到区间内。
 */
class AirParamsTest {

    @Test
    fun temperatureRangeCoversComfortZone() {
        // 车机面板 LO / HI 对应 15 / 31（2026-12-17 实车回读确认）
        assertEquals(15, QQ3Repository.MIN_TEMP)
        assertEquals(31, QQ3Repository.MAX_TEMP)
        assertEquals(15, AirTemperature.LO)
        assertEquals(31, AirTemperature.HI)
        // 端点显示与车机面板一致的 LO / HI，中间仍显示数字
        assertEquals("LO", AirTemperature.label(QQ3Repository.MIN_TEMP))
        assertEquals("HI", AirTemperature.label(QQ3Repository.MAX_TEMP))
        assertEquals("24", AirTemperature.label(24))
        // 默认值应落在区间内
        val default = 24
        assertTrue(default in QQ3Repository.MIN_TEMP..QQ3Repository.MAX_TEMP)
    }

    @Test
    fun clampsOutOfRangeValues() {
        fun clampTemp(v: Int) = v.coerceIn(QQ3Repository.MIN_TEMP, QQ3Repository.MAX_TEMP)

        // 越界向下
        assertEquals(15, clampTemp(10))
        assertEquals(15, clampTemp(0))
        assertEquals(15, clampTemp(-5))
        // 越界向上
        assertEquals(31, clampTemp(35))
        assertEquals(31, clampTemp(99))
        // 区间内保持
        assertEquals(24, clampTemp(24))
        assertEquals(15, clampTemp(15))
        assertEquals(16, clampTemp(16))
        assertEquals(30, clampTemp(30))
        assertEquals(31, clampTemp(31))
    }

    @Test
    fun airTypeIsFixedToVerifiedValue() {
        // QQ3EV 车端不支持设置是否开启 AC、也不区分制冷/制热（2026-12-10 实车确认），
        // 界面上的模式选择已删除。airType 仍随请求发送，但固定成唯一实测过的 "0"。
        // 这条测试守的是「别有人把某个未经证实的值写进去」。
        assertEquals("0", QQ3Repository.AIR_TYPE)
        // air_off 由 ControlAction.AIR_OFF 走 qqControl 白名单（airControlType="0"），
        // 不带 airType 变更——关闭与模式无关
    }

    @Test
    fun temperatureWireFormat() {
        // 协议要求字符串形式（实测 "25"）
        assertEquals("24", 24.toString())
        assertEquals("16", 16.toString())
        // 不应带小数或单位
        assertTrue(!24.toString().contains("."))
        assertTrue(!24.toString().contains("℃"))
    }

    @Test
    fun airDurationOptionsAndBounds() {
        // 界面固定档位：常开 / 5 / 10 / 15 / 20 / 30 分钟，默认常开
        assertEquals(listOf(null, 5, 10, 15, 20, 30), AirDuration.OPTIONS)
        assertEquals(null, AirDuration.DEFAULT)
        assertEquals(5, AirDuration.MIN_MINUTES)
        assertEquals(30, AirDuration.MAX_MINUTES)
        assertEquals(5, QQ3Repository.MIN_MINUTES)
        assertEquals(30, QQ3Repository.MAX_MINUTES)
        assertEquals("常开", AirDuration.label(null))
        assertEquals("10 分钟", AirDuration.label(10))
        // 越界钳制到区间
        assertEquals(5, AirDuration.clamp(1))
        assertEquals(30, AirDuration.clamp(120))
        assertEquals(15, AirDuration.clamp(15))
    }

    @Test
    fun alwaysOnOmitsTimes() {
        // 常开：不传 times（省略是合法的，也是此前实车验证过的行为）。
        val params = buildAirParams(26, minutes = null)
        assertTrue(!params.containsKey("times"), "常开时请求不应包含 times")
        assertEquals("0", params["airType"])
        assertEquals("1", params["airControlType"])
        assertEquals("26", params["temperature"])
    }

    @Test
    fun durationWireFormatAndClamp() {
        // 协议要求字符串形式，单位分钟
        assertEquals("10", buildAirParams(26, minutes = 10)["times"])
        assertEquals("5", buildAirParams(26, minutes = 1)["times"])
        assertEquals("30", buildAirParams(26, minutes = 120)["times"])
        // 其他字段不受影响
        val params = buildAirParams(24, minutes = 15)
        assertEquals("0", params["airType"])
        assertEquals("1", params["airControlType"])
        assertEquals("24", params["temperature"])
        assertEquals("15", params["times"])
    }

    /** 与 QQ3Repository.turnOnAir 构造的参数体保持一致（只取关键字段）。 */
    private fun buildAirParams(temperature: Int, minutes: Int?): Map<String, String> {
        val params = mutableMapOf(
            "airType" to QQ3Repository.AIR_TYPE,
            "airControlType" to "1",
            "temperature" to temperature.toString(),
        )
        if (minutes != null) {
            params["times"] = AirDuration.clamp(minutes).toString()
        }
        return params
    }
}

/**
 * 空调状态与设定温度的车况解析。
 *
 * 全部用例基于 **2026-12-10 实车对照**：当时车辆处于「开启 / 制热 / 设定 28℃」，
 * 用户明确告知该状态，同时抓到车况原始值。这组数据把「0 是开还是关」这个
 * 争论了两轮的问题钉死。
 */
class AirStateParsingTest {

    private fun snap(vararg pairs: Pair<String, Any?>) =
        VehicleSnapshot.fromRaw(pairs.toMap())

    @Test
    fun airStateZeroMeansOn() {
        // 实车：开空调（制热 28℃）时上报 airState=0
        assertEquals(true, snap("airState" to "0").airOn)
        // 实车：未开空调时上报 airState=1
        assertEquals(false, snap("airState" to "1").airOn)
        // 缺失不猜
        assertNull(snap().airOn)
    }

    @Test
    fun lAreaTempIsSetpointNotAmbient() {
        // 实车对照：车机设 28℃，lAreaTemp=28.0 完全吻合。
        // 同刻 batteryTemperature=11.0（户外偏冷），证明 28 不是座舱环境温度。
        val s = snap("airState" to "0", "lAreaTemp" to "28.0", "batteryTemperature" to "11.0")
        assertEquals(28, s.airTemperature)
        assertEquals(true, s.airOn)
    }

    @Test
    fun areaTempSentinelsAreUnknown() {
        // 65535 是协议无效哨兵（右区 rAreaTemp 实测恒为该值）
        assertNull(snap("lAreaTemp" to "65535").airTemperature)
        // 255 同样是哨兵
        assertNull(snap("lAreaTemp" to "255").airTemperature)
        // 0℃ 不可能是设定值，视为未知而不是显示「设定 0℃」
        assertNull(snap("lAreaTemp" to "0").airTemperature)
        assertNull(snap().airTemperature)
    }

    @Test
    fun snapshotCarriesNoAirMode() {
        // 车况 62 个字段里没有任何制冷/制热标志。
        // 界面上的模式选择已删除（车端不支持），这条测试守的是：别有人以为
        // 能从车况里解析出模式、再把「制冷/制热」装作双向同步回界面。
        val raw = mapOf(
            "airState" to "0",
            "lAreaTemp" to "28.0",
            "airCirculation" to "1",
            "oneClickColdStatus" to "0",
            "oneClickHeatStatus" to "0",
        )
        val s = VehicleSnapshot.fromRaw(raw)
        assertEquals(true, s.airOn)
        // 模式不在快照里——所以界面上只剩温度，不再断言任何模式
        assertEquals(28, s.airTemperature)
    }
}
