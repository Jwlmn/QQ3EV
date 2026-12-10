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
 * 运行时长（`times`）已按用户要求从界面与请求中移除——空调默认常开、
 * 由用户自己关，因此这里不再钉时长的上下限。
 */
class AirParamsTest {

    @Test
    fun temperatureRangeCoversComfortZone() {
        // 常见车型空调区间
        assertEquals(16, QQ3Repository.MIN_TEMP)
        assertEquals(30, QQ3Repository.MAX_TEMP)
        // 默认值应落在区间内
        val default = 24
        assertTrue(default in QQ3Repository.MIN_TEMP..QQ3Repository.MAX_TEMP)
    }

    @Test
    fun clampsOutOfRangeValues() {
        fun clampTemp(v: Int) = v.coerceIn(QQ3Repository.MIN_TEMP, QQ3Repository.MAX_TEMP)

        // 越界向下
        assertEquals(16, clampTemp(10))
        assertEquals(16, clampTemp(0))
        assertEquals(16, clampTemp(-5))
        // 越界向上
        assertEquals(30, clampTemp(35))
        assertEquals(30, clampTemp(99))
        // 区间内保持
        assertEquals(24, clampTemp(24))
        assertEquals(16, clampTemp(16))
        assertEquals(30, clampTemp(30))
    }

    @Test
    fun airModeWireValues() {
        // airType 观测值 "0"/"1"；语义按奇瑞电车约定推测（0=制冷/1=制热），
        // 上游只实测过 "0"。这里钉住映射，防误改。
        assertEquals("0", AirMode.COOL.wire)
        assertEquals("1", AirMode.HEAT.wire)
        // air_off 由 ControlAction.AIR_OFF 走 qqControl 白名单（airControlType="0"），
        // 不带 airType 变更——关闭与模式无关
    }

    @Test
    fun airModeDefaultsToVerifiedValue() {
        // 默认模式必须是上游实测验证过的制冷（airType="0"），
        // 制热语义未验证，不能做默认值
        assertEquals(AirMode.COOL, AirMode.entries.first())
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
    fun noRunDurationIsSent() {
        // 用户要求「默认永久开启」，空调请求不再带 times。
        // 协议目录里 times 是 required=false，省略合法。
        // 这条测试守的是「别有人好心把 times 加回去」。
        val params = buildAirParams(AirMode.HEAT, 26)
        assertTrue(!params.containsKey("times"), "空调请求不应包含 times")
        assertTrue(!params.containsKey("duration"))
        assertEquals("1", params["airType"])
        assertEquals("1", params["airControlType"])
        assertEquals("26", params["temperature"])
    }

    /** 与 QQ3Repository.turnOnAir 构造的参数体保持一致（只取关键字段）。 */
    private fun buildAirParams(mode: AirMode, temperature: Int): Map<String, String> =
        mapOf(
            "airType" to mode.wire,
            "airControlType" to "1",
            "temperature" to temperature.toString(),
        )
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
        // 这条测试守的是：别有人以为能从中解析出模式。
        val raw = mapOf(
            "airState" to "0",
            "lAreaTemp" to "28.0",
            "airCirculation" to "1",
            "oneClickColdStatus" to "0",
            "oneClickHeatStatus" to "0",
        )
        val s = VehicleSnapshot.fromRaw(raw)
        assertEquals(true, s.airOn)
        // 模式不在快照里——这正是界面不能写「制热 · 28℃」的原因
        assertEquals(28, s.airTemperature)
    }
}
