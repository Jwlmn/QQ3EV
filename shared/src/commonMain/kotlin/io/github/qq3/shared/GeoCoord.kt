package io.github.qq3.shared

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * WGS84 → GCJ02 坐标转换（国测局加密偏移）。
 *
 * ## 为什么需要
 *
 * 车厂**不同接口下发的坐标系不一致**，而且从字段名完全看不出来。
 * 2026-12-09 用「反查 AOI 距离」逐接口实测，结论如下：
 *
 * | 接口 | 字段 | 坐标系 | 是否需要转换 |
 * |---|---|---|---|
 * | `/asd/v1/rt/data` | `lon` / `lat` | **GCJ02** | ❌ 不需要 |
 * | `/drive/record/day` | `startPlace` / `endPlace` | **WGS84** | ✅ 需要 |
 * | `/drive/record/day` | `points[]` | **GCJ02** | ❌ 不需要 |
 *
 * 高德地图只认 GCJ02。把 WGS84 直接画上去会整体偏移约 500 米。
 *
 * ## 两条硬证据（都是反查 AOI 距离）
 *
 * **1. 行程起终点是 WGS84** —— `startPlace` 转 GCJ02 后与 `points[0]` **完全相等**
 * （差值 0.0，7 条行程全部吻合）：
 *
 * ```
 * startPlace 原值   116.913185,38.276943   → 反查「爱华能空气能展销中心 173m」（错）
 * startPlace 转GCJ  116.91892869,38.27743694 → 反查 AOI「狮城新悦府 0m」（对，用户的家）
 * points[0] 实际    116.9189286910326,38.27743694033364（与转换结果一致）
 * ```
 *
 * **2. 车况坐标是 GCJ02** —— 原值反查就落在用户实际位置，转换后反而跑偏：
 *
 * ```
 * rt/data 原值   117.316094,38.360814   → 反查 AOI「红星美凯龙 4.27m」（对）
 * rt/data 转GCJ  117.32239041,38.36156657 → 反查「西湖公园 19m」（错，隔壁公园）
 * ```
 *
 * 即：车停红星美凯龙时，`rt/data` 给的就是 GCJ02；对它做转换会把车挪到公园里。
 *
 * ## 约定
 *
 * 转换**只在数据边界做一次**（目前只有 `TripEntry.fromRaw`），
 * 之后整条链路（领域模型、UI、地图 HTML）拿到的都是 GCJ02，
 * 地图层不再做任何坐标变换。
 *
 * 算法为标准近似式，与高德官方 `assistant/coordinate/convert` 接口对比：
 * 经度误差 < 2e-7 度（约 2 厘米），可忽略。
 */
object GeoCoord {

    private const val PI = 3.141592653589793
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594323

    /**
     * WGS84 坐标转 GCJ02。
     *
     * 中国境外坐标原样返回（GCJ02 只在中国范围内加偏）。
     */
    fun wgs84ToGcj02(lon: Double, lat: Double): TrackPoint {
        if (outOfChina(lon, lat)) return TrackPoint(lon, lat)

        var dLat = transformLat(lon - 105.0, lat - 35.0)
        var dLon = transformLon(lon - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI)
        dLon = (dLon * 180.0) / (A / sqrtMagic * cos(radLat) * PI)
        return TrackPoint(lon + dLon, lat + dLat)
    }

    /** 便捷重载：对可能为 null 的坐标做转换，任一为 null 则返回 null。 */
    fun wgs84ToGcj02(lon: Double?, lat: Double?): TrackPoint? {
        if (lon == null || lat == null) return null
        return wgs84ToGcj02(lon, lat)
    }

    private fun outOfChina(lon: Double, lat: Double): Boolean =
        lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y +
            0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y +
            0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
