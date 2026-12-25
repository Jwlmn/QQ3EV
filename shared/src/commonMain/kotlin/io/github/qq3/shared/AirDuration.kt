package io.github.qq3.shared

/**
 * 空调开启时长规则。
 *
 * 协议字段 `times`（分钟）：随 `/asc/v1/vc/airControl` 的开启请求一起下发，
 * 到达时长后车端自动关闭空调。**不传 `times` 表示常开**（由用户手动关闭），
 * 这是此前已经实车验证过的行为，因此保留为默认值。
 *
 * 协议没有定义时长范围；这里只暴露旧版客户端与 SDK 使用过的
 * 5–30 分钟固定档位，避免把未经证实的边界值发给服务端。
 */
object AirDuration {

    /** 常开：请求中不携带 `times` 字段。 */
    val ALWAYS: Int? = null

    /** 时长下限（分钟）。 */
    const val MIN_MINUTES = 5

    /** 时长上限（分钟）。 */
    const val MAX_MINUTES = 30

    /** 默认值：常开，保持现有行为不变。 */
    val DEFAULT: Int? = ALWAYS

    /** 界面提供的固定档位：常开 / 5 / 10 / 15 / 20 / 30 分钟。 */
    val OPTIONS: List<Int?> = listOf(null, 5, 10, 15, 20, 30)

    /** 把任意分钟数钳制到 [MIN_MINUTES, MAX_MINUTES]。 */
    fun clamp(minutes: Int): Int = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)

    /** 展示文案：常开 / `N 分钟`。 */
    fun label(minutes: Int?): String = if (minutes == null) "常开" else "$minutes 分钟"
}
