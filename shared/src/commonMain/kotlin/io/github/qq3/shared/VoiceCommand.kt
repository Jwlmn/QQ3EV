package io.github.qq3.shared

/**
 * 外部语音入口（小爱同学训练计划「打开网页」等）通过 deep link 发起的车控请求。
 *
 * 只开放空调开关：它们与空调页按钮同属低风险动作，页面上点击也是直接下发。
 * 车锁、车窗、后备箱、寻车等高风险或需要控制密码的动作**不在白名单内**，
 * 避免任何能构造链接的应用绕过 App 内的二次确认与控制密码流程。
 */
object VoiceCommand {
    const val SCHEME = "qq3"
    const val HOST = "control"

    private const val PREFIX = "$SCHEME://$HOST/"

    /**
     * 解析 `qq3://control/<action>`，仅接受 `air_on` / `air_off`。
     *
     * 查询参数、片段与末尾斜杠会被忽略；scheme / host 大小写不敏感。
     * 其它 scheme、host、动作一律返回 null，由调用方忽略。
     */
    fun parse(raw: String?): ControlAction? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (!text.startsWith(PREFIX, ignoreCase = true)) return null
        val action = text.substring(PREFIX.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
            .lowercase()
        return when (action) {
            ControlAction.AIR_ON.wire -> ControlAction.AIR_ON
            ControlAction.AIR_OFF.wire -> ControlAction.AIR_OFF
            else -> null
        }
    }
}

/**
 * 一次待执行的语音请求。
 *
 * [requestedAt] 用于过期判断：应用锁未解锁或车辆信息还在加载时，请求会等待；
 * 超过时限仍未就绪就丢弃，避免几分钟后打开 App 时旧指令突然执行。
 */
data class VoiceRequest(
    val action: ControlAction,
    val requestedAt: Long,
)
