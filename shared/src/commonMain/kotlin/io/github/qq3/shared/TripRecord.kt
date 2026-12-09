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
    /** 行驶时长（分钟） */
    val durationMinutes: Int?,
    /** 行驶距离（km） */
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
