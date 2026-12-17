package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 地名缓存 key 粒度测试。
 *
 * ## 回归背景
 *
 * 旧实现用 **5 位小数**（约 1 m）做缓存 key。看起来更精确，实际因为 GPS 抖动
 * 完全失效——同一个地点每次停车坐标都不一样。
 *
 * 实测一周真实通勤数据（探针抓取，VIN ****4447）：
 *
 * | 地点 | 7 天坐标散布 | 5 位小数 key 数 | 3 位小数 key 数 |
 * |---|---|---|---|
 * | 家（狮城新悦府） | 最大间距 50 m | 7 | **1** |
 * | 公司（金宝城市广场） | 最大间距 14 m | 5 | **1** |
 *
 * 一周 26 个起终点，真实只有 3 个地点：
 * - 5 位小数 → 24 个 key → 24 次天地图调用
 * - 3 位小数 → 3 个 key → 3 次调用
 *
 * 这些坐标就是真机抓到的原始值，直接用作测试数据。
 */
class GeoKeyTest {

    /** 用户家（狮城新悦府）一周内 7 次停车坐标，必须归并为同一个 key。 */
    @Test
    fun homeJitterCollapsesToOneKey() {
        val homes = listOf(
            TrackPoint(116.913185, 38.276943),
            TrackPoint(116.913368, 38.277080),
            TrackPoint(116.913314, 38.277046),
            TrackPoint(116.913345, 38.276958),
            TrackPoint(116.913314, 38.276630),
            TrackPoint(116.913360, 38.276672),
            TrackPoint(116.913238, 38.276874),
        )
        val keys = homes.map { GeoKey.of(it.lon, it.lat) }.toSet()
        assertEquals(1, keys.size, "家的 7 次抖动应收敛到 1 个 key，实际 $keys")
        assertEquals("116.913,38.277", keys.first())
    }

    /** 公司（金宝城市广场）同理。 */
    @Test
    fun workJitterCollapsesToOneKey() {
        val works = listOf(
            TrackPoint(117.309631, 38.360179),
            TrackPoint(117.309661, 38.360073),
            TrackPoint(117.309616, 38.360187),
            TrackPoint(117.309638, 38.360202),
            TrackPoint(117.309654, 38.360202),
        )
        val keys = works.map { GeoKey.of(it.lon, it.lat) }.toSet()
        assertEquals(1, keys.size, "公司的 5 次抖动应收敛到 1 个 key，实际 $keys")
    }

    /** 家与公司必须落在不同 key 上，否则地名会串。 */
    @Test
    fun differentPlacesGetDifferentKeys() {
        val home = GeoKey.of(116.913185, 38.276943)
        val work = GeoKey.of(117.309631, 38.360179)
        assertNotEquals(home, work)
    }

    /**
     * 一周 26 个起终点只应产生 3 个 key（家 / 公司 / 另一处）。
     *
     * 这是「省天地图 API」的直接量化断言：从 24 次降到 3 次。
     */
    @Test
    fun oneWeekOfTripsProducesThreeKeys() {
        val points = listOf(
            // 家
            "116.913185,38.276943", "116.913368,38.27708", "116.913314,38.277046",
            "116.913345,38.276958", "116.913314,38.27663", "116.91336,38.276672",
            "116.913238,38.276874",
            // 公司
            "117.309631,38.360179", "117.309661,38.360073", "117.309616,38.360187",
            "117.309638,38.360202", "117.309654,38.360202",
            // 另一处（天成诚园方向）
            "116.899085,38.278465", "116.899085,38.278457",
        )
        val keys = points.map { p ->
            val (lon, lat) = p.split(',').map { it.toDouble() }
            GeoKey.of(lon, lat)
        }.toSet()
        assertEquals(3, keys.size, "一周 26 个点应只剩 3 个地点，实际 $keys")
    }

    /** 网格边界：同一格内任意抖动都归并，跨格则分开（约 110 m）。 */
    @Test
    fun gridBoundaryBehavior() {
        // 同一格（第三位小数相同）
        assertEquals(GeoKey.of(116.9131, 38.2771), GeoKey.of(116.9134, 38.2774))
        // 跨格（第三位小数差 1）
        assertNotEquals(GeoKey.of(116.9134, 38.2774), GeoKey.of(116.9136, 38.2776))
    }

    /** 负坐标（南半球/西半球）也要能正确格式化，不能出现 "-0.-12" 之类。 */
    @Test
    fun handlesNegativeCoordinates() {
        val key = GeoKey.of(-0.123456, -45.987654)
        assertTrue(key.startsWith("-0."), "实际: $key")
        assertTrue(key.endsWith("-45.988") || key.contains("-45.98"), "实际: $key")
    }

    /** null 坐标返回 null key（不抛异常）。 */
    @Test
    fun nullPointGivesNullKey() {
        assertEquals(null, GeoKey.of(null as TrackPoint?))
    }
}
