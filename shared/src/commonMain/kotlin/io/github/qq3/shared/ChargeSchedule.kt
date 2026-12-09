package io.github.qq3.shared

/**
 * 充电预约计划。
 *
 * 字段对应 NTSP `/asd/v1/vehicle/charge` 返回，2026-12-09 实测格式：
 * ```
 * { "plans": [{ "chargeStartTime":"22:00", "chargeEndTime":"08:00",
 *               "weekdayArr":"1,2,3,4,5,6,7", "switchStatus":"1",
 *               "chargeLongMins":600 }],
 *   "chargeSwitchStatus":"1" }
 * ```
 *
 * 注意：SDK 的设置接口是**整条替换**语义，不支持多条计划。
 */
data class ChargeSchedule(
    val startTime: String,
    val endTime: String,
    /** 协议周值 1=周一 … 7=周日 */
    val weekdays: Set<Int>,
    /** 单条计划开关 */
    val planEnabled: Boolean,
    /** 预约总开关 */
    val masterEnabled: Boolean,
    /** 服务端算出的时长（分钟），仅用于展示 */
    val durationMinutes: Int?,
) {
    companion object {
        /** 默认值：与官方 App 常见预设一致（22:00 → 次日 08:00，每天） */
        val Default = ChargeSchedule(
            startTime = "22:00",
            endTime = "08:00",
            weekdays = (1..7).toSet(),
            planEnabled = true,
            masterEnabled = true,
            durationMinutes = 600,
        )
    }
}

/**
 * 星期选项。
 *
 * 协议值 1..7 对应周一..周日（实测「每天」为 1,2,3,4,5,6,7）。
 * 单独星期的映射未在 QQ3 上逐项验证，故 UI 直接按此顺序展示。
 */
enum class Weekday(val wire: Int, val label: String) {
    MON(1, "一"), TUE(2, "二"), WED(3, "三"),
    THU(4, "四"), FRI(5, "五"), SAT(6, "六"), SUN(7, "日");

    companion object {
        fun fromWire(value: Int): Weekday? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * 计算跨天时长（分钟）。
 *
 * 文档语义：结束时间早于开始时间时视为次日。
 * 相同时间视为零时长，调用方应拒绝（有全天/零时长歧义）。
 */
fun chargeDurationMinutes(start: String, end: String): Int? {
    val a = parseMinutes(start) ?: return null
    val b = parseMinutes(end) ?: return null
    val diff = (b - a + 1440) % 1440
    return if (diff == 0) null else diff
}

/**
 * "HH:mm" → 当日分钟数；格式非法返回 null。
 *
 * 严格两位：协议与服务端都用 "08:00" 形式，"8:00" 视为非法，
 * 避免因宽泛解析把用户输入的笔误当成有效时间。
 */
fun parseMinutes(hhmm: String): Int? {
    val parts = hhmm.split(":")
    if (parts.size != 2) return null
    if (parts[0].length != 2 || parts[1].length != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

/** 分钟数 → "HH:mm" */
fun formatMinutes(total: Int): String {
    val t = ((total % 1440) + 1440) % 1440
    return "${(t / 60).toString().padStart(2, '0')}:${(t % 60).toString().padStart(2, '0')}"
}
