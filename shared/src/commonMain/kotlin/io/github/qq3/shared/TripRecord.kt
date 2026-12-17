package io.github.qq3.shared

/**
 * 单次行程摘要。
 *
 * 数据来源：NTSP `/asd/v1/vehicle/drive/record/last`
 * 实测返回：`{"consumeTime":"52","distance":"37.9","distanceSum":"0.0","consumeTimeSum":"0"}`
 *
 * ⚠️ 字段命名陷阱：`last` 接口里 `distance` 是**距离(km)**，
 * 但 `last/detail` 接口里 `distance` 是**时长(分钟)**、`mileage` 才是距离。
 * 两个接口同名字段含义相反，解析时必须分开处理。
 */
data class TripSummary(
    /** 行程时长（分钟） */
    val durationMinutes: Int?,
    /** 行程距离（km） */
    val distanceKm: Double?,
) {
    companion object {
        fun fromLast(raw: Map<String, Any?>): TripSummary {
            fun num(key: String): Double? = raw[key]?.toString()?.toDoubleOrNull()
            return TripSummary(
                durationMinutes = num("consumeTime")?.toInt(),
                distanceKm = num("distance"),
            )
        }
    }
}

/**
 * 行程详情。
 *
 * 来源：`/asd/v1/vehicle/drive/record/last/detail`
 * 实测返回：`{"distance":"52","mileage":"37.9","points":[...]}`
 *
 * 注意：这里的 `distance` 是**时长(分钟)**，`mileage` 是**距离(km)**。
 */
data class TripDetail(
    val durationMinutes: Int?,
    val distanceKm: Double?,
    /** 轨迹点数量（不解析坐标，仅用于展示「有轨迹」） */
    val trackPointCount: Int,
) {
    val hasTrack: Boolean get() = trackPointCount > 1

    companion object {
        fun fromRaw(raw: Map<String, Any?>): TripDetail {
            fun num(key: String): Double? = raw[key]?.toString()?.toDoubleOrNull()
            val points = raw["points"]
            // 必须是纯 Kotlin List：调用方要先经 QQ3Repository 的 JSON 转换，
            // org.json.JSONArray 不实现 List，直接 as? List<*> 会恒为 null。
            val count = (points as? List<*>)?.size ?: 0
            return TripDetail(
                // 该接口的 distance 是时长，不是距离
                durationMinutes = num("distance")?.toInt(),
                distanceKm = num("mileage"),
                trackPointCount = count,
            )
        }
    }
}

/**
 * 单个轨迹点（十进制度，**GCJ02**）。
 *
 * 约定：进入领域模型的坐标统一是 GCJ02（车厂轨迹/车况原生坐标）。
 * 服务端 `points[]` 原生就是 GCJ02；`startPlace`/`endPlace` 与车况 `lon`/`lat`
 * 是 WGS84，已在各自的 `fromRaw` 里转好，见 [GeoCoord] 的实测证据。
 *
 * 因此**地图层不需要也不应该再做任何坐标变换**——再转一次会偏移约 500 米。
 */
data class TrackPoint(
    val lon: Double,
    val lat: Double,
)

/**
 * 行程轨迹（由 last/detail 的 points 解析）。
 *
 * 解析规则：跳过缺字段/非法数值的点；少于 2 个点视为无有效轨迹。
 *
 * 坐标属敏感位置数据。早期实现「只在内存、不落盘」；引入本地行程库后
 * 改为：**仅保存在本机数据库、不上传、不共享**，用户可在「我的 → 清除缓存」
 * 一键删除。厂商 `/drive/record` 只保留最近 7 天，不落盘则历史会永久丢失。
 * 详见 [TripStore]。
 */
data class TripTrack(
    val points: List<TrackPoint>,
) {
    val isValid: Boolean get() = points.size >= 2

    companion object {
        fun fromPoints(raw: Any?): TripTrack {
            // 传进来的必须是纯 Kotlin List（Map 元素同理）——
            // 调用方负责把 org.json 结构转换掉，见 QQ3Repository.toPlain。
            val list = raw as? List<*> ?: return TripTrack(emptyList())
            val parsed = list.mapNotNull { item ->
                val o = item as? Map<*, *> ?: return@mapNotNull null
                val lon = o["lon"]?.toString()?.toDoubleOrNull() ?: return@mapNotNull null
                val lat = o["lat"]?.toString()?.toDoubleOrNull() ?: return@mapNotNull null
                // 粗过滤：中国境外坐标直接丢弃（经纬度 swapped 等脏数据防御）
                if (lon in 73.0..136.0 && lat in 3.0..54.0) TrackPoint(lon, lat) else null
            }
            return TripTrack(parsed)
        }
    }
}

/**
 * 行程记录开关状态。
 *
 * 来源：`/asd/v1/vehicle/drive/record/state`
 * 实测返回：`{"switchState":1,"openTime":"2026-06-16 14:51:42",...}`
 */
data class TripSettings(
    val enabled: Boolean?,
    /** 位置记录开关 */
    val positionEnabled: Boolean?,
    val openTime: String?,
) {
    companion object {
        fun fromRaw(raw: Map<String, Any?>): TripSettings = TripSettings(
            enabled = raw["switchState"]?.toString()?.let { it == "1" },
            positionEnabled = raw["positionSwitchState"]?.toString()?.let { it == "1" },
            openTime = raw["openTime"]?.toString()?.takeIf { it.isNotBlank() },
        )
    }
}

/**
 * 单次行程条目（行程记录列表的一项）。
 *
 * 来源：`/asd/v1/vehicle/drive/record/day`（参数名 `day`，形如 "2026-12-09"）。
 * 实测一天最多两段（早晚通勤），每段自带起终点坐标与起止时刻。
 *
 * 字段说明：
 * - [startTime] / [endTime]：服务端原始 `"yyyy-MM-dd HH:mm:ss"`，展示时只取时分。
 * - [startPoint] / [endPoint]：**已转换为 GCJ02** 的起终点坐标。
 *   服务端 `startPlace`/`endPlace` 是 WGS84，在 [fromRaw] 里已转换，
 *   下游可直接用于外部地图跳转；天地图展示/地名反查前再在边界转 WGS84。
 * - [mileageKm]：距离（km）。注意同接口的 `distance` 是**分钟**，别弄反。
 * - [track]：该段轨迹（服务端 `points[]` 本来就是 GCJ02，未做转换）；点数 < 2 视为无轨迹。
 */
data class TripEntry(
    /** 归属日期，如 "2026-12-09" */
    val day: String,
    /** 行程唯一 id（服务端 id，用于列表 key 与跳转定位） */
    val id: String?,
    val startTime: String?,
    val endTime: String?,
    val startPoint: TrackPoint?,
    val endPoint: TrackPoint?,
    val mileageKm: Double?,
    val durationMinutes: Int?,
    val track: TripTrack,
) {
    val hasTrack: Boolean get() = track.isValid

    /** 起止时刻，展示用：「06:53 → 07:45」；缺失时退回「—」。 */
    val timeRange: String
        get() {
            val s = startTime?.let(::hhmm) ?: "—"
            val e = endTime?.let(::hhmm) ?: "—"
            return "$s → $e"
        }

    companion object {
        fun fromRaw(day: String, raw: Map<String, Any?>): TripEntry? {
            fun str(key: String): String? =
                raw[key]?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            fun dbl(key: String): Double? = str(key)?.toDoubleOrNull()

            val startTime = str("startTime")
            val endTime = str("endTime")
            // startPlace/endPlace 是 WGS84（见 GeoCoord 的实测证据），
            // 在这里就转成 GCJ02，下游（地图/反查地名）一律按 GCJ02 处理。
            val start = parsePlace(str("startPlace"))?.let { wgs ->
                GeoCoord.wgs84ToGcj02(wgs.lon, wgs.lat)
            }
            val end = parsePlace(str("endPlace"))?.let { wgs ->
                GeoCoord.wgs84ToGcj02(wgs.lon, wgs.lat)
            }
            // points[] 服务端已经是 GCJ02，**不能**再转，否则整条轨迹偏移约 500m
            val track = TripTrack.fromPoints(raw["points"])

            // 没有任何可展示内容时丢弃该条，避免列表出现空行
            if (startTime == null && endTime == null && start == null && end == null) return null

            return TripEntry(
                day = day,
                id = str("id"),
                startTime = startTime,
                endTime = endTime,
                startPoint = start,
                endPoint = end,
                // 该接口的 distance 是时长（分钟），mileage 才是距离（km）
                mileageKm = dbl("mileage"),
                durationMinutes = dbl("distance")?.toInt()
                    ?: dbl("runningTime")?.toInt(),
                track = track,
            )
        }

        /** 解析 `"lon,lat"` 字符串；格式不对返回 null（不猜测）。 */
        fun parsePlace(value: String?): TrackPoint? {
            val parts = value?.split(',') ?: return null
            if (parts.size != 2) return null
            val lon = parts[0].trim().toDoubleOrNull() ?: return null
            val lat = parts[1].trim().toDoubleOrNull() ?: return null
            // 与 TrackPoint 解析保持同一套粗过滤
            if (lon !in 73.0..136.0 || lat !in 3.0..54.0) return null
            return TrackPoint(lon, lat)
        }
    }
}

/** 从 `"2026-12-09 06:53:36"` 取 `"06:53"`；解析不了原样返回。 */
fun hhmm(timestamp: String): String {
    val space = timestamp.indexOf(' ')
    if (space < 0 || space + 6 > timestamp.length) return timestamp
    return timestamp.substring(space + 1, space + 6)
}

/**
 * 把「HH:mm」格式的分钟数格式化为可读文本。
 *
 * 例：52 → "52 分钟"，125 → "2 小时 5 分"
 */
fun formatDuration(minutes: Int?): String {
    if (minutes == null || minutes < 0) return "—"
    if (minutes < 60) return "$minutes 分钟"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) "$h 小时" else "$h 小时 $m 分"
}

/** 距离格式化：一位小数，去掉多余的 .0 */
fun formatDistance(km: Double?): String {
    if (km == null || km < 0) return "—"
    val rounded = (km * 10).toInt() / 10.0
    return if (rounded % 1.0 == 0.0) "${rounded.toInt()} km" else "$rounded km"
}
