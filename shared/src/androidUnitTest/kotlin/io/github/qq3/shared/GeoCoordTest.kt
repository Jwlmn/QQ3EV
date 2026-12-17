package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 坐标系转换回归测试。
 *
 * ## 回归背景（真实踩坑，2026-12-09）
 *
 * 车厂不同接口下发的坐标系**不一致**，且从文档和字段名完全看不出来：
 *
 * | 接口 | 字段 | 坐标系 | 转换 |
 * |---|---|---|---|
 * | `/asd/v1/rt/data` | `lon`/`lat` | GCJ02 | 不需要 |
 * | `/drive/record/day` | `startPlace`/`endPlace` | WGS84 | 需要 |
 * | `/drive/record/day` | `points[]` | GCJ02 | 不需要 |
 *
 * 曾经踩过两次相反的坑：
 * 1. 一开始对 `points[]` 也做了 wgs2gcj → 轨迹整体偏移约 500 米；
 * 2. 后来误判「服务端全是 GCJ02」把纠偏全关掉 → 起终点和首页定位又偏了 500 米。
 *
 * 判定依据是下面这条**硬等式**：同一条行程里，`startPlace` 转 GCJ02 后
 * 与 `points[0]` 完全相等（7 条行程实测，差值 0.0）。这说明两者只差一次转换。
 */
class GeoCoordTest {

    /**
     * 核心回归锁：startPlace(WGS84) 转 GCJ02 必须等于 points[0]。
     *
     * 数据来自真机抓取的真实行程（2026-12-09，VIN ****4447）。
     * 只要这条等式不成立，就说明坐标系判断出了问题。
     */
    @Test
    fun startPlaceConvertsToPointsFirst() {
        // 服务端 startPlace 原值（WGS84）
        val startPlaceLon = 116.913185
        val startPlaceLat = 38.276943
        // 同一条行程 points[0] 的实际值（GCJ02）
        val pointsFirstLon = 116.9189286910326
        val pointsFirstLat = 38.27743694033364

        val gcj = GeoCoord.wgs84ToGcj02(startPlaceLon, startPlaceLat)
        assertEquals(pointsFirstLon, gcj.lon, 1e-9, "startPlace 转 GCJ02 应等于 points[0]")
        assertEquals(pointsFirstLat, gcj.lat, 1e-9)
    }

    /** endPlace 同理，且转换后应落在用户实际目的地（红星美凯龙/金宝城市广场）。 */
    @Test
    fun endPlaceConvertsToPointsLast() {
        val gcj = GeoCoord.wgs84ToGcj02(117.309631, 38.360179)
        assertEquals(117.31591055964837, gcj.lon, 1e-9)
        assertEquals(38.36092016725862, gcj.lat, 1e-9)
    }

    /** 偏移量应落在 WGS84→GCJ02 的典型区间（国内约 300~600 米），太小或太大都说明算错了。 */
    @Test
    fun offsetIsInExpectedRange() {
        val wgsLon = 116.913185
        val wgsLat = 38.276943
        val gcj = GeoCoord.wgs84ToGcj02(wgsLon, wgsLat)

        // 用粗略换算：1 度纬度 ≈ 111320m，1 度经度 ≈ 111320*cos(lat)
        val dLatMeters = (gcj.lat - wgsLat) * 111_320.0
        val dLonMeters = (gcj.lon - wgsLon) * 111_320.0 * kotlin.math.cos(Math.toRadians(wgsLat))
        val distance = kotlin.math.sqrt(dLatMeters * dLatMeters + dLonMeters * dLonMeters)

        assertTrue(
            distance in 300.0..600.0,
            "WGS84→GCJ02 偏移应在 300~600 米，实际 ${distance.toInt()} 米",
        )
    }

    /** 境外坐标不加偏（GCJ02 只在中国范围内生效）。 */
    @Test
    fun outsideChinaIsUnchanged() {
        val lon = -122.4194
        val lat = 37.7749
        val gcj = GeoCoord.wgs84ToGcj02(lon, lat)
        assertEquals(lon, gcj.lon)
        assertEquals(lat, gcj.lat)
    }

    /** GCJ02 → WGS84 应与正向转换互为逆运算（天地图展示/反查前使用）。 */
    @Test
    fun gcj02ToWgs84RoundTrips() {
        val wgsLon = 116.913185
        val wgsLat = 38.276943
        val gcj = GeoCoord.wgs84ToGcj02(wgsLon, wgsLat)
        val back = GeoCoord.gcj02ToWgs84(gcj.lon, gcj.lat)
        assertEquals(wgsLon, back.lon, 1e-7)
        assertEquals(wgsLat, back.lat, 1e-7)
    }

    /** 车况坐标（GCJ02）转回 WGS84 后应回到车厂原始 WGS84 附近。 */
    @Test
    fun vehicleGcj02ToWgs84() {
        val back = GeoCoord.gcj02ToWgs84(117.316094, 38.360814)
        assertEquals(117.3098139725706, back.lon, 1e-7)
        assertEquals(38.36007250606722, back.lat, 1e-7)
    }

    /** 境外坐标反向转换也不加偏。 */
    @Test
    fun outsideChinaGcj02ToWgs84IsUnchanged() {
        val lon = -122.4194
        val lat = 37.7749
        val wgs = GeoCoord.gcj02ToWgs84(lon, lat)
        assertEquals(lon, wgs.lon)
        assertEquals(lat, wgs.lat)
    }

    /** null 坐标安全透传，不抛异常。 */
    @Test
    fun nullCoordinatesAreSafe() {
        assertEquals(null, GeoCoord.wgs84ToGcj02(null, 38.2))
        assertEquals(null, GeoCoord.wgs84ToGcj02(116.9, null))
    }

    /**
     * 端到端：TripEntry 解析后起终点已是 GCJ02，且与轨迹首末点重合。
     *
     * 这条锁住「数据边界转换」这个架构约定——如果将来有人在别处又加一次
     * 转换，或者把转换挪走，这条会失败。
     */
    @Test
    fun tripEntryEndpointsMatchTrackEnds() {
        val raw = mapOf(
            "startPlace" to "116.913185,38.276943",
            "endPlace" to "117.309631,38.360179",
            "startTime" to "2026-12-09 06:53:36",
            "endTime" to "2026-12-09 07:45:16",
            "mileage" to "37.891",
            "distance" to "52",
            "points" to listOf(
                mapOf("lon" to "116.9189286910326", "lat" to "38.27743694033364"),
                mapOf("lon" to "117.31591055964837", "lat" to "38.36092016725862"),
            ),
        )
        val entry = assertNotNull(TripEntry.fromRaw("2026-12-09", raw))
        val start = assertNotNull(entry.startPoint)
        val end = assertNotNull(entry.endPoint)

        assertEquals(entry.track.points.first().lon, start.lon, 1e-9, "起点应与轨迹首点重合")
        assertEquals(entry.track.points.last().lon, end.lon, 1e-9, "终点应与轨迹末点重合")
    }

    /**
     * 首页车况坐标**不能**转：rt/data 的 lon/lat 已经是 GCJ02。
     *
     * 实测（车停红星美凯龙）：原值反查 AOI「红星美凯龙 4.27m」（对）；
     * 若误转一次，会落到「西湖公园 19m」（隔壁公园）。这条锁住"别多转"。
     */
    @Test
    fun vehicleSnapshotKeepsCoordinatesAsIs() {
        val snapshot = VehicleSnapshot.fromRaw(
            mapOf(
                "lon" to "117.316094",
                "lat" to "38.360814",
            )
        )
        assertEquals(117.316094, assertNotNull(snapshot.longitude), 1e-9)
        assertEquals(38.360814, assertNotNull(snapshot.latitude), 1e-9)
    }
}
