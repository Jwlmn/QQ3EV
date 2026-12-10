package io.github.qq3.shared

/**
 * QQ3 可用的车控动作。
 *
 * 严格对应 SDK `qqControl(vin, action)` 的白名单——只有这 7 个动作在
 * QQ3 上做过实车核对。其他动作（寻车、立即充电）实测返回 A08980 无权限，
 * 因此不放进 UI。
 */
enum class ControlAction(
    val wire: String,
    val label: String,
    /** 需二次确认：会真实改变车身物理状态（车锁、车窗） */
    val requiresConfirm: Boolean,
) {
    // 车锁与车窗的 5 个动作全部二次确认。
    //
    // 曾经只有「解锁 / 开窗」要确认，理由是它们更危险。用户实测后要求统一：
    // 上锁与关窗同样是不可逆地改变车身状态（钥匙不在身上时上锁会把人挡在车外），
    // 而漏确认一次就是实车动作，代价远高于多点一次弹窗。
    LOCK("lock", "上锁", true),
    UNLOCK("unlock", "解锁", true),
    WINDOW_CLOSE("window_close", "关窗", true),
    WINDOW_VENT("window_vent", "车窗留缝", true),
    WINDOW_OPEN("window_open", "开窗", true),
    AIR_ON("air_on", "开空调 25℃", false),
    AIR_OFF("air_off", "关空调", false),
    ;

    companion object {
        fun fromWire(wire: String): ControlAction? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * 空调运行模式。
 *
 * 对应协议 `airType` 字段（抓包观测值 "0"/"1"）。语义未在上游文档中
 * 明确验证——按奇瑞电车通用约定推测：0=制冷（AC 压缩机）、1=制热
 * （PTC 加热，无热泵车型暖风不需要压缩机）。实车验证前的推测值，
 * 验证后如有出入需调换。
 */
enum class AirMode(val wire: String, val label: String, val hint: String) {
    COOL("0", "制冷", "压缩机运行（AC），降温除湿"),
    HEAT("1", "制热", "PTC 加热，不开压缩机（暖风）"),
}

/**
 * 命令执行结果。
 *
 * 关键语义（来自 docs/cloud-protocol.md）：
 * - `accepted` 只代表服务端**受理**，不代表车已执行。
 * - 只有匹配 VIN + seq 的最终回执才算成功。
 * - `uncertain` 绝不可自动重发。
 */
sealed interface CommandOutcome {
    /** 提交成功且拿到最终成功回执 */
    data class Success(val seq: String) : CommandOutcome

    /** 提交受理，但回执超时——结果未知，保留 ticket 供后续查询 */
    data class Pending(val seq: String) : CommandOutcome

    /** 明确失败，带服务端原因（如"车辆已启动，无法执行"） */
    data class Failed(val seq: String, val code: String, val reason: String) : CommandOutcome

    /** 网络中断/5xx，结果不确定——禁止自动重发 */
    data class Uncertain(val seq: String, val message: String) : CommandOutcome
}
