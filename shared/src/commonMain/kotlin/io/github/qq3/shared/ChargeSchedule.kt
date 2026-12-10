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
 * 规范化为「可编辑」形态：重复日为空时回落到每天。
 *
 * 服务端可能返回 weekdayArr 为空或全非法的旧计划。若把这套值直接塞进草稿，
 * 界面会呈现出「一天都不选」的死状态——保存按钮永久禁用，用户还会以为
 * 是自己的操作冲突。这里统一回落到「每天」，让表单始终可编辑。
 */
fun ChargeSchedule.normalizedForEditing(): ChargeSchedule =
    if (weekdays.isEmpty()) copy(weekdays = (1..7).toSet()) else this

/**
 * 用户可改的字段是否与另一份计划一致（忽略服务端派生字段）。
 *
 * 只比 开始/结束/重复日/总开关 四项。[durationMinutes] 和 [planEnabled] 是由服务端
 * 算出或下发的派生值：用户改了时段后它不会跟着变，若参与比较会让「是否脏」
 * 永远为 true，保存按钮就失去意义。
 */
fun ChargeSchedule.sameEditableFieldsAs(other: ChargeSchedule?): Boolean =
    other != null &&
        startTime == other.startTime &&
        endTime == other.endTime &&
        weekdays == other.weekdays &&
        masterEnabled == other.masterEnabled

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

/**
 * "HH:mm" → 半小时序号（0..47，0 = 00:00、47 = 23:30），就近吸附。
 *
 * 为什么用「半小时序号」而不是分开的时/分：充电预约的实际精度就是半小时
 * （用户只会填整点或半点）。把时间当成一个 48 档的刻度值后，
 * 「往后半小时」是一次操作、跨小时与跨天自动进位、也不会出现 24:00 这类非法值。
 * 这是纯函数，单独放这里是为了能写单测——时分换算的差一错误正是最容易踩的地方。
 *
 * 吸附规则：0–14 分归当前整点，15–44 分归半点，45 分以上归下一整点。
 * 用**就近**而不是向下截断：服务端给 07:52 时，最近刻度是 08:00；
 * 截断会给出 07:30，与用户看到的时钟方向相反。
 *
 * 解析失败时回落到 0（00:00）：时间字段非法时，宁可让用户从 00:00 重新点，
 * 也不猜一个可能偏离很远的值。
 */
fun halfHourSlot(hhmm: String): Int {
    val total = parseMinutes(hhmm) ?: return 0
    val hour = total / 60
    val minute = total % 60
    val slot = when {
        minute < 15 -> hour * 2
        minute < 45 -> hour * 2 + 1
        else -> (hour + 1) * 2
    }
    return slot.mod(HALF_HOUR_SLOTS)
}

/**
 * 半小时序号 → "HH:mm"。
 *
 * 用 `mod` 而不是 `%`：Kotlin 的 `%` 对负数返回负值，00:00 点「−」时序号会变成 -1，
 * 只有取模才能正确回绕到 23:30。同理 23:30 点「+」回绕到 00:00。
 */
fun slotToTime(slot: Int): String {
    val s = slot.mod(HALF_HOUR_SLOTS)
    val hour = s / 2
    val minute = if (s % 2 == 0) "00" else "30"
    return "${hour.toString().padStart(2, '0')}:$minute"
}

/** 一天里的半小时档位数：24 × 2。 */
const val HALF_HOUR_SLOTS: Int = 48
