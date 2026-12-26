package io.github.qq3.shared

/** 原因文本的保存上限：超出部分截掉，避免异常堆栈式的内容整段落库。 */
const val COMMAND_REASON_MAX_LENGTH: Int = 120

/**
 * 一条本地保存的指令记录。
 *
 * 保存「动作名 + 结果 + 时间 + 来源 +（失败时的）原因」：
 * - 不保存 VIN、坐标、控制密码、token 或服务端原始回执；
 * - [reason] 只在失败 / 结果未知时有值，是经过翻译与截断的提示文案，
 *   与当时弹给用户看的那句话一致（见 [recordReason]），不含任何凭据；
 * - 结果只区分成功 / 已受理 / 失败 / 结果未知，足够回答「我上次点的是什么、成没成」。
 * - 来源区分手机端下发与穿戴端下发。
 */
data class RecentCommand(
    val timestampMillis: Long,
    val label: String,
    val outcome: CommandRecordOutcome,
    val source: CommandSource = CommandSource.PHONE,
    /** 失败 / 结果未知的原因；成功、已受理与升级前的旧记录为空。 */
    val reason: String = "",
    /** 数据库行 id；内存中的旧记录可能为 0，仅用于同一行结果的回填。 */
    val id: Long = 0L,
)

/** 指令记录的四种结果，与 [CommandOutcome] 一一对应。 */
enum class CommandRecordOutcome(val label: String) {
    Success("成功"),
    Pending("已受理"),
    Failed("失败"),
    Uncertain("结果未知"),
}

/** 指令来源：手机端 / 穿戴端。 */
enum class CommandSource(val label: String) {
    PHONE("手机"),
    WEAR("穿戴"),
}

/** 「我的」页卡片最多展示的条数；完整历史在二级页分页展示。 */
const val COMMAND_HISTORY_CARD_LIMIT: Int = 3

/** 指令历史二级页每页条数。 */
const val COMMAND_HISTORY_PAGE_SIZE: Int = 50

/** 指令历史的一页 + 是否还有更早的记录。 */
data class CommandHistoryPageResult(
    val items: List<RecentCommand>,
    val hasMore: Boolean,
)

/** 车控结果 → 指令记录结果（一一对应，不改变原有语义）。 */
fun CommandOutcome.recordOutcome(): CommandRecordOutcome = when (this) {
    is CommandOutcome.Success -> CommandRecordOutcome.Success
    is CommandOutcome.Pending -> CommandRecordOutcome.Pending
    is CommandOutcome.Failed -> CommandRecordOutcome.Failed
    is CommandOutcome.Uncertain -> CommandRecordOutcome.Uncertain
}

/**
 * 车控结果 → 可落库的原因文案；成功 / 已受理返回空串。
 *
 * 失败走 [friendlyControlFailure]（与提示条同一句话）；
 * 结果未知保留底层给出的说明（如「网络超时」），用户点开气泡时要能看出是哪一类问题。
 */
fun CommandOutcome.recordReason(): String = when (this) {
    is CommandOutcome.Failed -> friendlyControlFailure(code, reason).sanitizeReason()
    is CommandOutcome.Uncertain -> message.sanitizeReason()
    else -> ""
}

/** 落库前统一清洗：去首尾空白、限制长度；空串保持为空，不写入占位符。 */
fun String.sanitizeReason(): String = trim().take(COMMAND_REASON_MAX_LENGTH)
