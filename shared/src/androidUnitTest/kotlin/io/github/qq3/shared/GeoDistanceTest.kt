package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 「车距我多远」的距离计算与显示格式。
 *
 * 两条硬约定：
 * 1. **坐标系先对齐再算**：手机是 WGS84、车况是 GCJ02，混用会凭空多出约 500 米。
 * 2. **拿不到就显示「—」**：null / NaN 一律不猜测。
 */
class GeoDistanceTest {

    /** 家（狮城新悦府）的两种坐标表示，来自真机实测（见 GeoCoordTest）。 */
    private val homeWgsLon = 116.913185
    private val homeWgsLat = 38.276943
    private val homeGcjLon = 116.9189286910326
    private val homeGcjLat = 38.27743694033364

    @Test
    fun samePointIsZero() {
        assertEquals(0.0, GeoCoord.distanceMeters(homeGcjLon, homeGcjLat, homeGcjLon, homeGcjLat), 1e-6)
    }

    /** 纬度差 0.01° ≈ 1112 米（1 度纬度 ≈ 111.19 km）。 */
    @Test
    fun latitudeDegreeMatchesKnownLength() {
        val d = GeoCoord.distanceMeters(117.3, 38.36, 117.3, 38.37)
        assertTrue(d in 1105.0..1120.0, "0.01° 纬度差应约 1112 米，实际 $d")
    }

    /**
     * 核心回归锁：手机坐标必须先转 GCJ02 再算。
     *
     * 手机与车在同一处：手机报 WGS84，车况报 GCJ02。正确做法是 0 米；
     * 若跳过转换直接相减，会凭空多出约 500 米。
     */
    @Test
    fun phoneCoordinateIsConvertedBeforeDistance() {
        val d = GeoCoord.phoneToCarMeters(homeWgsLon, homeWgsLat, homeGcjLon, homeGcjLat)
        assertTrue(d != null && d < 1.0, "手机与车同点应为 0 米，实际 $d")

        val naive = GeoCoord.distanceMeters(homeWgsLon, homeWgsLat, homeGcjLon, homeGcjLat)
        assertTrue(naive in 400.0..600.0, "不转换的误差应约 500 米，实际 $naive")
    }

    /** 任一坐标缺失或非有限值 → null，不猜测。 */
    @Test
    fun missingCoordinatesReturnNull() {
        assertNull(GeoCoord.phoneToCarMeters(null, homeWgsLat, homeGcjLon, homeGcjLat))
        assertNull(GeoCoord.phoneToCarMeters(homeWgsLon, null, homeGcjLon, homeGcjLat))
        assertNull(GeoCoord.phoneToCarMeters(homeWgsLon, homeWgsLat, null, homeGcjLat))
        assertNull(GeoCoord.phoneToCarMeters(homeWgsLon, homeWgsLat, homeGcjLon, null))
        assertNull(GeoCoord.phoneToCarMeters(Double.NaN, homeWgsLat, homeGcjLon, homeGcjLat))
        assertNull(GeoCoord.phoneToCarMeters(homeWgsLon, homeWgsLat, Double.POSITIVE_INFINITY, homeGcjLat))
    }

    /** 显示格式：百米级用米，公里级一位小数，满 100 km 不带小数。 */
    @Test
    fun formatDistanceBuckets() {
        assertEquals("0 m", GeoCoord.formatDistance(0.0))
        assertEquals("280 m", GeoCoord.formatDistance(280.4))
        assertEquals("950 m", GeoCoord.formatDistance(949.6))
        assertEquals("1.0 km", GeoCoord.formatDistance(950.0))
        assertEquals("1.0 km", GeoCoord.formatDistance(1049.0))
        assertEquals("3.2 km", GeoCoord.formatDistance(3_234.0))
        assertEquals("99.9 km", GeoCoord.formatDistance(99_949.0))
        assertEquals("100 km", GeoCoord.formatDistance(99_950.0))
        assertEquals("120 km", GeoCoord.formatDistance(120_400.0))
    }

    @Test
    fun formatDistanceUnknown() {
        assertEquals("—", GeoCoord.formatDistance(null))
        assertEquals("—", GeoCoord.formatDistance(Double.NaN))
        assertEquals("—", GeoCoord.formatDistance(Double.POSITIVE_INFINITY))
        assertEquals("—", GeoCoord.formatDistance(-5.0))
    }

    @Test
    fun formatCoordKeepsFiveDecimals() {
        assertEquals("38.36095", GeoCoord.formatCoord(38.36095104414662))
        assertEquals("117.31584", GeoCoord.formatCoord(117.31584138225786))
        assertEquals("-0.50000", GeoCoord.formatCoord(-0.5))
        assertEquals("0.00000", GeoCoord.formatCoord(0.0))
        assertEquals("—", GeoCoord.formatCoord(Double.NaN))
        assertEquals("—", GeoCoord.formatCoord(Double.POSITIVE_INFINITY))
    }
}
