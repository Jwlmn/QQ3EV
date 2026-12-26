package io.github.qq3.shared

/**
 * 手环 / 手表远控常驻通知的文案与长度约束。
 *
 * 放在 commonMain 是为了设置页（commonMain）与 Android 服务（androidapp）
 * 共用同一份默认值和上限，避免两处各写一遍后不一致。
 */
object WearNotificationCopy {
    const val DEFAULT_TITLE = "穿戴设备远控已开启"
    const val DEFAULT_TEXT = "喜羊羊，我一定会回来的！"

    /** 通知栏标题可用宽度有限，超出会被系统截断。 */
    const val MAX_TITLE_LENGTH = 24

    const val MAX_TEXT_LENGTH = 48
}
