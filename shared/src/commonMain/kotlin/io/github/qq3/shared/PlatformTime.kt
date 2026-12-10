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
