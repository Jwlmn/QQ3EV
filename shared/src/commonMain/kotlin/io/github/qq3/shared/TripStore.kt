package io.github.qq3.shared

/**
 * 行程本地持久化。
 *
 * ## 为什么要落盘
 *
 * 车厂 `/drive/record` 实测只返回**最近 7 天**（2026-12-09 验证：12-03 ~ 12-09）。
 * 超过这个窗口的历史行程在服务端就查不到了，只能靠本地累积。
 *
 * 另外地名反查要调高德接口，有配额与延迟，结果也值得复用（见 [GeoKey]）。
 *
 * ## 隐私约定（有意变更）
 *
 * 早期实现遵循「坐标只在内存、不落盘」。内置本地库后该约定改为：
 * **坐标仅保存在本机数据库，不上传、不共享**；用户可在「我的」页一键清除。
 *
 * ## 平台实现
 *
 * - Android：`android.database.sqlite.SQLiteOpenHelper`（系统内置，无额外依赖）
 * - Desktop：`org.xerial:sqlite-jdbc`
 *
 * 两者共用本文件里的 [SCHEMA] 与行映射，避免 DDL 漂移。
 */
interface TripStore {

    /**
     * 读取某 VIN 的全部本地行程，按开始时间倒序。
     *
     * 不联网、不抛异常——本地库不可用时返回空列表，让上层退化为纯在线模式。
     */
    fun loadTrips(vin: String): List<TripEntry>

    /**
     * 写入或更新一批行程（按 trip id upsert）。
     *
     * 已存在则覆盖：厂商数据可能修正里程/时长，本地不应保留旧值。
     */
    fun saveTrips(vin: String, trips: List<TripEntry>)

    /** 查地名缓存；未命中返回 null。 */
    fun findPlaceName(geoKey: String): String?

    /** 写地名缓存。 */
    fun savePlaceName(geoKey: String, name: String)

    /**
     * 清除某 VIN 的全部本地数据（行程 + 该车用到的地名）。
     *
     * 供「我的」页的「清除缓存」使用。地名缓存跨 VIN 共享，
     * 因此这里只删行程，地名由 [clearAll] 处理。
     */
    fun clearTrips(vin: String)

    /** 清除全部本地数据（行程 + 地名缓存）。 */
    fun clearAll()

    /** 本地占用统计，用于在设置页展示。 */
    fun stats(vin: String): TripStoreStats
}

/** 本地缓存统计。 */
data class TripStoreStats(
    val tripCount: Int,
    val placeCount: Int,
    /** 最早一条行程的日期（"yyyy-MM-dd"），无数据为 null */
    val earliestDay: String?,
    /** 最晚一条行程的日期 */
    val latestDay: String?,
)

/**
 * 地名缓存 key：坐标按 **3 位小数**（约 110 m 网格）取整。
 *
 * ## 为什么是 3 位
 *
 * GPS 抖动会让同一个地点每次停车坐标都不同。实测一周真实通勤数据：
 *
 * | 地点 | 7 天坐标散布 | 5 位小数 key 数 | 3 位小数 key 数 |
 * |---|---|---|---|
 * | 家（狮城新悦府） | 最大间距 50 m | 7 | **1** |
 * | 公司（金宝城市广场） | 最大间距 14 m | 5 | **1** |
 *
 * 一周 26 个起终点其实只有 3 个真实地点：
 * - 5 位小数（旧实现）→ 24 个 key → 24 次高德调用
 * - 3 位小数 → 3 个 key → 3 次调用
 *
 * 110 m 网格对「地点名」足够——高德返回的 POI/AOI 本身就是这个尺度。
 */
object GeoKey {
    /** 坐标 → 缓存 key。 */
    fun of(lon: Double, lat: Double): String =
        "${round(lon, 3)},${round(lat, 3)}"

    fun of(point: TrackPoint?): String? =
        point?.let { of(it.lon, it.lat) }

    /**
     * 定点格式化。
     *
     * 符号必须单独处理：直接用整数除法取整数部分时，`-0.123` 会被截断成 `0`，
     * 再拼上 `abs(余数)` 得到 `0.123`——符号丢失，南北/东西半球坐标会撞车。
     * 这里先取绝对值拆分，最后再补负号。
     */
    private fun round(value: Double, decimals: Int): String {
        var factor = 1L
        repeat(decimals) { factor *= 10 }
        val scaled = kotlin.math.round(kotlin.math.abs(value) * factor).toLong()
        val intPart = scaled / factor
        val fracText = (scaled % factor).toString().padStart(decimals, '0')
        val sign = if (value < 0 && scaled != 0L) "-" else ""
        return "$sign$intPart.$fracText"
    }
}

/**
 * 建表语句（Android / Desktop 共用，避免 DDL 漂移）。
 *
 * `trip` 用 `(vin, trip_id)` 复合主键：trip id 是服务端雪花 id，全局唯一，
 * 但按 VIN 分区能让「清除某车数据」与查询都走索引。
 */
internal object TripSchema {
    const val VERSION = 1

    val STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS trip (
            vin TEXT NOT NULL,
            trip_id TEXT NOT NULL,
            day TEXT NOT NULL,
            start_time TEXT,
            end_time TEXT,
            start_lon REAL,
            start_lat REAL,
            end_lon REAL,
            end_lat REAL,
            mileage_km REAL,
            duration_min INTEGER,
            track_json TEXT,
            synced_at INTEGER NOT NULL,
            PRIMARY KEY (vin, trip_id)
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_trip_vin_day ON trip (vin, day DESC)",
        """
        CREATE TABLE IF NOT EXISTS place (
            geo_key TEXT NOT NULL PRIMARY KEY,
            name TEXT NOT NULL,
            resolved_at INTEGER NOT NULL
        )
        """.trimIndent(),
    )
}
