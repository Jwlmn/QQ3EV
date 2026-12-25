package io.github.qq3.shared

import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.roundToInt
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
 * 领域模型统一保留 GCJ02（车厂轨迹/车况原生坐标）。展示到天地图
 * （CGCS2000，接近 WGS84）时，在边界用 [gcj02ToWgs84] 转回去；
 * 把 WGS84 直接画到高德系地图会整体偏移约 500 米，反之亦然。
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
 * WGS84 → GCJ02 转换**只在数据边界做一次**（`TripEntry.fromRaw`），
 * 之后整条链路（领域模型、UI）拿到的都是 GCJ02。
 * 天地图展示/逆地理编码前再用 [gcj02ToWgs84] 转回 WGS84，同样只在边界做一次。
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

    /**
     * GCJ02 坐标转回 WGS84（天地图/CGCS2000 使用）。
     *
     * 领域模型仍保持 GCJ02（车厂轨迹/车况原生坐标），只在天地图边界转回。
     * 采用迭代反解：每轮用 [wgs84ToGcj02] 正向计算并修正误差。
     */
    fun gcj02ToWgs84(lon: Double, lat: Double): TrackPoint {
        if (outOfChina(lon, lat)) return TrackPoint(lon, lat)
        var wgsLon = lon
        var wgsLat = lat
        repeat(4) {
            val gcj = wgs84ToGcj02(wgsLon, wgsLat)
            wgsLon -= (gcj.lon - lon)
            wgsLat -= (gcj.lat - lat)
        }
        return TrackPoint(wgsLon, wgsLat)
    }

    /**
     * 手机（WGS84）到车（GCJ02）的距离，米。
     *
     * 两个坐标系在这里对齐：手机坐标先转 GCJ02 再算。车况坐标
     * （`/asd/v1/rt/data`）已经是 GCJ02，**不要**对它再转（见上文实测证据）。
     * 任一坐标缺失或非有限值时返回 null。
     */
    fun phoneToCarMeters(
        phoneLon: Double?,
        phoneLat: Double?,
        carLon: Double?,
        carLat: Double?,
    ): Double? {
        if (phoneLon == null || phoneLat == null || carLon == null || carLat == null) return null
        if (!phoneLon.isFinite() || !phoneLat.isFinite() || !carLon.isFinite() || !carLat.isFinite()) return null
        val p = wgs84ToGcj02(phoneLon, phoneLat)
        return distanceMeters(p.lon, p.lat, carLon, carLat)
    }

    /**
     * 两点间的球面距离（米），Haversine 公式。
     *
     * ⚠️ 两个点**必须已在同一坐标系**（都是 GCJ02 或都是 WGS84）。
     * GCJ02 相对 WGS84 的偏移是渐变的，同城两点各自偏移量几乎相同，
     * 相减后误差远小于定位自身的误差，因此在 GCJ02 下直接算即可。
     * 混用坐标系（一个 GCJ02、一个 WGS84）会凭空多出约 500 米——
     * 这是加「距我多远」时最容易踩的坑。
     */
    fun distanceMeters(
        lon1: Double,
        lat1: Double,
        lon2: Double,
        lat2: Double,
    ): Double {
        val r = 6_371_000.0 // 地球平均半径（米）
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val sinLat = sin(dLat / 2)
        val sinLon = sin(dLon / 2)
        val h = sinLat * sinLat + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sinLon * sinLon
        // 夹住浮点误差：h 理论上在 [0,1]，超出会让 asin/sqrt 产生 NaN
        val clamped = h.coerceIn(0.0, 1.0)
        return 2 * r * atan2(sqrt(clamped), sqrt(1 - clamped))
    }

    /**
     * 距离显示文案。
     *
     * - 约 1 km 以上：一位小数 + km（「3.2 km」），满 100 km 不带小数
     * - 不足 1 km：整数米（「280 m」）
     * - [meters] 为 null / 非有限值：「—」，不猜测
     *
     * 不显示到 10 米粒度：室内定位的误差通常是几十到几百米，
     * 写成「3.24 km」只会让人误以为它很精确。
     */
    fun formatDistance(meters: Double?): String {
        if (meters == null || !meters.isFinite() || meters < 0) return "—"
        if (meters < 950.0) return "${meters.roundToInt()} m"
        // 先按「十分之一公里」取整，避免 Double 直接拼字符串出现 3.2000000000000002
        val kmTenths = (meters / 100.0).roundToInt()
        val km = kmTenths / 10.0
        return if (km >= 100.0) "${km.roundToInt()} km" else "${km} km"
    }

    /**
     * 经纬度显示：保留 5 位小数（约 1 米精度），足够定位又不会在窄卡片上挤爆。
     *
     * 非有限值返回「—」；负数保留符号，小数部分补足 5 位。
     */
    fun formatCoord(value: Double): String {
        if (!value.isFinite()) return "—"
        val scaled = round(value * 100_000.0).toLong()
        val negative = scaled < 0
        val absScaled = abs(scaled)
        val whole = absScaled / 100_000
        val fraction = absScaled % 100_000
        return (if (negative) "-" else "") +
            "$whole.${fraction.toString().padStart(5, '0')}"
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
