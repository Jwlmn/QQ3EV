package io.github.qq3.shared

/**
 * 行程本地持久化。
 *
 * ## 为什么要落盘
 *
 * 车厂 `/drive/record` 实测只返回**最近 7 天**（2026-12-09 验证：12-03 ~ 12-09）。
 * 超过这个窗口的历史行程在服务端就查不到了，只能靠本地累积。
 *
 * 另外地名反查要调天地图接口，有配额与延迟，结果也值得复用（见 [GeoKey]）。
 *
 * ## 隐私约定（有意变更）
 *
 * 早期实现遵循「坐标只在内存、不落盘」。内置本地库后该约定改为：
 * **坐标仅保存在本机数据库，不上传、不共享**；用户可在「我的」页一键清除。
 *
 * ## 平台实现
 *
 * - Android：`android.database.sqlite.SQLiteOpenHelper`（系统内置，无额外依赖）
 * 实现见 [io.github.qq3.shared.platform.AndroidTripStore]（系统 SQLiteOpenHelper）。
 */
interface TripStore {

    /**
     * 读取某 VIN 的全部本地行程，按开始时间倒序。
     *
     * 不联网、不抛异常——本地库不可用时返回空列表，让上层退化为纯在线模式。
     *
     * ⚠️ 列表页**不要**再用它：历史累积到一年后有 700+ 条带轨迹的行，
     * 全量读会把整段轨迹 JSON 一次性拉进内存。分页请用 [loadTripsPage]。
     */
    fun loadTrips(vin: String): List<TripEntry>

    /**
     * 分页读取本地行程：按 `day` 倒序取一页。
     *
     * ## 为什么按 day 而不是按 start_time 分页
     *
     * `start_time` 允许为 NULL（厂商偶发缺字段），用 `start_time < :cursor` 做键集
     * 会在 NULL 处断链——漏掉的记录再也翻不到。`day` 是 NOT NULL 且有
     * `idx_trip_vin_day` 索引，既是天然的展示分组单位，也是稳定的分页游标。
     *
     * ## 分页单位是「天」
     *
     * 列表本身就是按 day 分组的，因此页的粒度也取天：[limit] 是**天数**而不是条数。
     * 一条 `LIMIT n` 的行程查询会在某天中间截断，同一天的两段行程就分属两页，
     * 列表会冒出两个同名日期标题。取天则从根上避免这个问题。
     *
     * 一天通常 1~3 段（实测上下班通勤各一段），所以 7 天 ≈ 10~14 条，正好一屏多一点。
     *
     * @param beforeDay 游标：只取 `day < beforeDay` 的记录；null 表示从最新一页开始
     * @param limit 本页的天数（≥1）
     * @return 该页记录；[TripPageResult.hasMore] 表示是否还有更早的页
     */
    fun loadTripsPage(
        vin: String,
        beforeDay: String? = null,
        limit: Int = INITIAL_PAGE_DAYS,
    ): TripPageResult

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
 * 首屏加载天数（单位：**天**，不是条数）。
 *
 * 取 7 是为了与厂商 `/drive/record` 的窗口对齐（实测只返回最近 7 天）：
 * 首屏这一页正好覆盖「云端能提供的全部范围」，用户一打开看到的
 * 就是最新的一周，再往上滑才是纯本地累积的历史。
 */
const val INITIAL_PAGE_DAYS: Int = 7

/**
 * 触底累加的增量天数（单位：**天**）。
 *
 * 比首屏小，是因为累加发生在「用户正在滑动」的过程中：每页越小，
 * 追加时列表插入的幅度越小、越不容易把阅读位置顶走，也让
 * 「还有没有更多」的反馈来得更快（5 天 ≈ 8~10 条，一次追加半屏左右）。
 */
const val LOAD_MORE_PAGE_DAYS: Int = 5

/**
 * 一页本地行程 + 是否还有更早的页。
 *
 * [hasMore] 由存储层「多取一天」的探测得出，而不是靠结果条数推断——
 * 一天可能有 1~3 段，用条数与 limit 比较必然错判。
 */
data class TripPageResult(
    /** 该页行程，按 day 倒序、同一天内按 start_time 倒序 */
    val items: List<TripEntry>,
    /** 是否还有更早的历史（下次可继续用最后一行的 day 作游标） */
    val hasMore: Boolean,
) {
    /**
     * 下一页的游标：本页最后一条的 day。
     *
     * 传 null 给 [TripStore.loadTripsPage] 表示「从头开始」，
     * 因此空页返回 null——调用方据此不会误把第一页再取一遍。
     */
    val nextCursor: String? get() = items.lastOrNull()?.day
}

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
 * - 5 位小数（旧实现）→ 24 个 key → 24 次天地图调用
 * - 3 位小数 → 3 个 key → 3 次调用
 *
 * 110 m 网格对「地点名」足够——天地图返回的 POI 本身就是这个尺度。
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
 * 建表语句（与行映射同放共享层，避免各处 DDL 漂移）。
 *
 * `trip` 用 `(vin, trip_id)` 复合主键：trip id 是服务端雪花 id，全局唯一，
 * 但按 VIN 分区能让「清除某车数据」与查询都走索引。
 */
internal object TripSchema {
    /**
     * v2：地名反查改为「逆地理 + 周边类别搜索」，旧缓存里可能是错误的最近 POI 名，
     * 升级时清空 place 表重新解析（行程数据不动）。
     */
    const val VERSION = 2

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
