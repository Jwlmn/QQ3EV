package io.github.qq3.shared

import java.util.TimeZone
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Android 实现：用 `TimeZone.getDefault()` 在给定时刻的偏移。
 *
 * 传 `nowMillis` 而不是固定偏移，是为了让夏令时地区也能算对——
 * 偏移取「该时刻生效的那个」，而不是当前这一刻的。
 */
internal actual fun localUtcOffsetSeconds(nowMillis: Long): Int =
    TimeZone.getDefault().getOffset(nowMillis) / 1000

internal actual fun formatCommandTime(timestampMillis: Long, nowMillis: Long): String {
    val tz = TimeZone.getDefault()
    val now = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
    val then = Calendar.getInstance(tz).apply { timeInMillis = timestampMillis }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "MM-dd HH:mm"
    return SimpleDateFormat(pattern, Locale.getDefault())
        .apply { timeZone = tz }
        .format(Date(timestampMillis))
}

internal actual fun formatCommandDay(timestampMillis: Long): String {
    val tz = TimeZone.getDefault()
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        .apply { timeZone = tz }
        .format(Date(timestampMillis))
}
