package io.github.qq3.shared

import java.util.TimeZone

/**
 * Android 实现：用 `TimeZone.getDefault()` 在给定时刻的偏移。
 *
 * 传 `nowMillis` 而不是固定偏移，是为了让夏令时地区也能算对——
 * 偏移取「该时刻生效的那个」，而不是当前这一刻的。
 */
internal actual fun localUtcOffsetSeconds(nowMillis: Long): Int =
    TimeZone.getDefault().getOffset(nowMillis) / 1000
