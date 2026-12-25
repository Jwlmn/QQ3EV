package io.github.qq3.shared

/**
 * 一条本地保存的近期指令记录。
 *
 * 只保存「动作名 + 结果 + 时间」：
 * - 不保存 VIN、坐标、控制密码、token 或服务端原始错误文本；
 * - 结果只区分成功 / 已受理 / 失败 / 结果未知，足够回答「我上次点的是什么、成没成」。
 */
data class RecentCommand(
    val timestampMillis: Long,
    val label: String,
    val outcome: CommandRecordOutcome,
)

/** 指令记录的四种结果，与 [CommandOutcome] 一一对应。 */
enum class CommandRecordOutcome(val label: String) {
    Success("成功"),
    Pending("已受理"),
    Failed("失败"),
    Uncertain("结果未知"),
}

/** 近期指令保留条数上限。 */
const val RECENT_COMMAND_LIMIT = 20

/**
 * 把一条新记录放到最前，按时间倒序排列并截断到 [RECENT_COMMAND_LIMIT]。
 *
 * 单独抽成纯函数便于单测；存储层只负责读写，不参与排序。
 */
fun List<RecentCommand>.withRecentCommand(command: RecentCommand): List<RecentCommand> =
    (listOf(command) + this)
        .sortedByDescending { it.timestampMillis }
        .take(RECENT_COMMAND_LIMIT)
