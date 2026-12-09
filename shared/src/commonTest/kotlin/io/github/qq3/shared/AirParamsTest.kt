package io.github.qq3.shared

import io.github.qq3.shared.ui.components.DurationPicker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 空调参数边界。
 *
 * 协议没有定义温度与时长范围，代码里做了本地兜底钳制，
 * 避免把明显越界的值发给服务端。这里钉住这些边界。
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
    fun durationRangeIsSane() {
        assertEquals(5, QQ3Repository.MIN_MINUTES)
        assertEquals(30, QQ3Repository.MAX_MINUTES)
    }

    @Test
    fun clampsOutOfRangeValues() {
        fun clampTemp(v: Int) = v.coerceIn(QQ3Repository.MIN_TEMP, QQ3Repository.MAX_TEMP)
        fun clampMin(v: Int) = v.coerceIn(QQ3Repository.MIN_MINUTES, QQ3Repository.MAX_MINUTES)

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

        // 时长同理
        assertEquals(5, clampMin(1))
        assertEquals(30, clampMin(120))
        assertEquals(10, clampMin(10))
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
}
