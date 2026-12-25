package io.github.qq3.shared

/**
 * 本机时区相对 UTC 的偏移秒数（东八区为 +28800）。
 *
 * 存在的理由：车况接口下发的 `time` 是**服务端本地时间**（与设备本地时钟
 * 同一基准），而 [epochSeconds] 是纯日历算术、结果按 UTC 解释。两者直接
 * 相减会差一个时区偏移，在 UTC+8 下差值恒为负，导致时效提示永远算出 0。
 *
 * commonMain 拿不到平台时区 API，因此声明为 expect，由各平台提供实际值。
 */
internal expect fun localUtcOffsetSeconds(nowMillis: Long): Int

/**
 * 近期指令的时间显示：当天只显示 HH:mm，跨天显示 MM-dd HH:mm。
 *
 * commonMain 拿不到平台日期格式化 API，因此由平台提供；用本地时区。
 */
internal expect fun formatCommandTime(timestampMillis: Long, nowMillis: Long): String

/**
 * 指令记录的日期分组（本地时区，`yyyy-MM-dd`）。
 *
 * 指令历史二级页按天分组展示，与行程记录保持一致的阅读方式。
 */
internal expect fun formatCommandDay(timestampMillis: Long): String
