package io.github.qq3.shared

/**
 * 已知车控失败码的中文翻译（来自上游实测记录与社区文档）。
 *
 * 只做「码 → 更友好文案」的替换，不编造未知码的含义——
 * 未知码显示服务端原文或裸码，绝不猜测成"正常"。
 */
private val controlFailureHints: Map<String, String> = mapOf(
    // 车辆上电/启动状态下，锁车/车窗/空调等指令会被车辆本体拒绝
    "95" to "车辆已启动，无法远程执行。请熄火锁车后再试",
    "31" to "车辆已启动，无法远程执行。请熄火锁车后再试",
    // 上游实测：车未上锁时部分指令被拒
    "11" to "车门未上锁，无法执行该操作",
    // 车辆正在执行上一条指令（一次操作被重复下发或操作过快时常见）
    "A00082" to "车辆正在执行上一条指令，请稍后重试",
)

/**
 * 把车控失败提示翻译得更友好；非已知码原样保留。
 *
 * 手机端的提示条、穿戴端的记录与「近期指令」里保存的原因都用这一个函数，
 * 保证三处文案一致。放在 commonMain 是因为手环桥接层与手机界面分属不同模块。
 */
fun friendlyControlFailure(code: String, reason: String): String {
    val hint = controlFailureHints[code]
    // 内部 SDK 异常文案（如 "Chery SDK: business (A00082)"）不是服务端原话，不展示给用户。
    val serverText = reason.takeIf { it.isNotBlank() && !it.startsWith("Chery SDK:") }
    return when {
        // 已知码 + 无服务端内文：用我们的固定译文
        hint != null && serverText == null -> hint
        // 已知码 + 有内文：译文为主，服务端原话附在后面供排查
        hint != null -> "$hint（服务端说明：$serverText）"
        // 未知码：不编造含义，有内文给内文，没内文给裸码
        serverText != null -> serverText
        else -> "执行失败（码 $code）"
    }
}
