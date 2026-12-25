package io.github.qq3.shared

/**
 * QQ3 可用的车控动作。
 *
 * 前 7 个走 SDK `qqControl(vin, action)` 白名单，无需控制密码。
 * 寻车**需要控制凭证**：不带凭证时被服务端以 `A08980 无操作权限` 拒绝，
 * 带上由控制密码换来的 token（`x-Rc-Pwd`）才放行（2026-12-13 实车验证），
 * 见 [requiresCredential]。
 *
 * ⚠️ **充电启停不在此列**：2026-12-13 带同一个有效凭证下发，开始/停止仍返回
 * `A08980`——凭证本身没问题（寻车用它能过），是服务端对这一项单独不放行，
 * 原因未知。上游在捷途上对「发动机停机」记录了同样的现象。一个点了必然失败、
 * 还要先输密码的按钮只会让人以为密码错了，所以不放进界面。
 *
 * ⚠️ **后备箱 / 前备箱（2026-12-25 新增）**：上游控制目录里有对应 NTSP 路径，
 * 但 QQ3 尚未实车验证，可能被服务端以 `A08980 无操作权限` 或参数错误拒绝。
 * 按用户要求先不带控制密码直接下发；若实车返回 `A08980`，再改为
 * [requiresCredential] 走控制密码流程。四个动作都是物理动作，统一二次确认。
 */
enum class ControlAction(
    val wire: String,
    val label: String,
    /** 需二次确认：会真实改变车身物理状态（车锁、车窗） */
    val requiresConfirm: Boolean,
    /**
     * 需要控制密码：下发前必须先用密码换 token。
     *
     * 每次使用都要重新输入密码（不缓存 token、不保存密码），所以这类动作
     * **不再额外弹确认框**——密码框本身就承担了二次确认的作用。
     */
    val requiresCredential: Boolean = false,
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

    // ---- 后备箱 / 前备箱（协议路径来自上游控制目录，QQ3 未实机验证）----
    TRUNK_OPEN("trunk_open", "开启后备箱", true),
    TRUNK_CLOSE("trunk_close", "关闭后备箱", true),
    FRUNK_OPEN("frunk_open", "开启前备箱", true),
    FRUNK_CLOSE("frunk_close", "关闭前备箱", true),

    // ---- 需要控制密码的动作 ----
    //
    // 协议里的 `find_car` 有模式 1/2/3 三个取值，各自含义未核实。
    // 这里固定用 1——2026-12-13 实车验证通过的就是它，不碰没验证过的值。
    FIND_CAR("find_car", "寻车", false, requiresCredential = true),

    ;

    /**
     * 该动作执行成功后，车窗应当到达的档位；非车窗动作返回 null。
     *
     * 用途：下发被受理后立刻点亮对应按钮，填补「指令已发、车端还没上报」
     * 的那十几秒空档（实测上报间隔约 10 秒）。
     *
     * ⚠️ 这里只是**把用户意图记下来**，不是「用请求值反推状态」。
     * 真正的状态仍以 `VehicleSnapshot.windowMode` 为准，意图值有 60 秒超时，
     * 且立刻被车端上报覆盖。两套映射的关系见下方注释——它们**不是**同一套编码。
     */
    val windowTargetMode: WindowMode?
        get() = when (this) {
            WINDOW_CLOSE -> WindowMode.Closed
            WINDOW_VENT -> WindowMode.Vent
            WINDOW_OPEN -> WindowMode.Open
            else -> null
        }

    /**
     * 该动作执行成功后，车锁应当到达的状态；非车锁动作返回 null。
     *
     * 用途与 [windowTargetMode] 相同：下发被受理后立刻让按钮显示目标状态，
     * 填补「指令已发、车端还没上报」的空档。真实状态仍以
     * `VehicleSnapshot.doorLocked` 为准。
     */
    val doorLockTarget: Boolean?
        get() = when (this) {
            LOCK -> true
            UNLOCK -> false
            else -> null
        }

    companion object {
        fun fromWire(wire: String): ControlAction? = entries.firstOrNull { it.wire == wire }
    }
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
