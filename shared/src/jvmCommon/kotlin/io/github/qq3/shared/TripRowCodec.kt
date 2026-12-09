package io.github.qq3.shared

/**
 * 行程行 ↔ 领域对象映射（Android / Desktop 共用）。
 *
 * 两个平台各自用不同的 SQLite 驱动（系统 `android.database` vs `sqlite-jdbc`），
 * 但列顺序、JSON 编解码、空值处理必须完全一致——否则同一份数据在两端行为不同。
 * 因此把「列定义」与「值编解码」都集中在这里，平台实现只负责执行 SQL。
 */
internal object TripRowCodec {

    /** `trip` 表的列顺序；INSERT 与 SELECT 都按它来。 */
    val COLUMNS: List<String> = listOf(
        "vin", "trip_id", "day", "start_time", "end_time",
        "start_lon", "start_lat", "end_lon", "end_lat",
        "mileage_km", "duration_min", "track_json", "synced_at",
    )

    /**
     * 行程 → 一行的值数组（顺序同 [COLUMNS]）。
     *
     * `null` 原样保留：SQLite 里是 NULL，读回来还是 null，
     * 不会把「未知」变成 0 或空串（沿用项目「未知就是未知」的原则）。
     */
    fun encode(vin: String, trip: TripEntry, syncedAt: Long): List<Any?> = listOf(
        vin,
        trip.id ?: "",
        trip.day,
        trip.startTime,
        trip.endTime,
        trip.startPoint?.lon,
        trip.startPoint?.lat,
        trip.endPoint?.lon,
        trip.endPoint?.lat,
        trip.mileageKm,
        trip.durationMinutes,
        encodeTrack(trip.track),
        syncedAt,
    )

    /**
     * 一行 → 行程。
     *
     * [get] 按列序号取值：0=vin 1=trip_id 2=day ... 12=synced_at。
     * 任一必填列异常时返回 null，由调用方跳过该行（坏行不该让整页崩掉）。
     */
    fun decode(get: (Int) -> Any?): TripEntry? {
        val tripId = (get(1) as? String)?.takeIf { it.isNotBlank() }
        val day = (get(2) as? String)?.takeIf { it.isNotBlank() } ?: return null

        val startLon = get(5) as? Double
        val startLat = get(6) as? Double
        val endLon = get(7) as? Double
        val endLat = get(8) as? Double

        return TripEntry(
            day = day,
            id = tripId,
            startTime = get(3) as? String,
            endTime = get(4) as? String,
            startPoint = if (startLon != null && startLat != null) TrackPoint(startLon, startLat) else null,
            endPoint = if (endLon != null && endLat != null) TrackPoint(endLon, endLat) else null,
            mileageKm = get(9) as? Double,
            durationMinutes = (get(10) as? Number)?.toInt(),
            track = decodeTrack(get(11) as? String),
        )
    }

    /**
     * 轨迹 → JSON 字符串。
     *
     * 格式刻意压到最短（`[[lon,lat],...]` 而不是 `[{"lon":..}]`）：
     * 每段约 250 点，一年 700+ 段，省下的体积可观。
     * 空轨迹存 null，不是 "[]"——便于区分「没有轨迹」与「轨迹解析失败」。
     */
    fun encodeTrack(track: TripTrack): String? {
        if (track.points.isEmpty()) return null
        return track.points.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ",",
        ) { p -> "[${p.lon},${p.lat}]" }
    }

    /** JSON 字符串 → 轨迹。解析失败当作空轨迹，不抛异常。 */
    fun decodeTrack(json: String?): TripTrack {
        if (json.isNullOrBlank()) return TripTrack(emptyList())
        val points = mutableListOf<TrackPoint>()
        // 手写解析：格式完全由 encodeTrack 决定，无需完整 JSON 解析器。
        //
        // ⚠️ 外层数组的第一个 '[' 是整体起始符，不是点的起始符。
        // 早期实现在 i=0 时先匹配到它，把 "[[116.91" 当成一个点解析失败并跳过，
        // 导致每次都少第一个点（回归测试 trackJsonRoundTrips 抓到）。
        // 这里从第 1 个字符开始找内层 '['。
        var i = 1
        while (i < json.length) {
            val open = json.indexOf('[', i)
            if (open < 0) break
            val close = json.indexOf(']', open)
            if (close < 0) break
            val body = json.substring(open + 1, close)
            val comma = body.indexOf(',')
            if (comma > 0) {
                val lon = body.substring(0, comma).toDoubleOrNull()
                val lat = body.substring(comma + 1).toDoubleOrNull()
                if (lon != null && lat != null) points += TrackPoint(lon, lat)
            }
            i = close + 1
        }
        return TripTrack(points)
    }
}
