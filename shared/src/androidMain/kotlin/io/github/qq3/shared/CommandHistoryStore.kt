package io.github.qq3.shared

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 近期指令的本地持久化：SharedPreferences 里存一段 JSON 数组。
 *
 * 仅保存 [RecentCommand] 的三个字段（时间、动作名、结果），不保存任何凭据或
 * 车辆标识。损坏的条目会被跳过，而不是让整个列表读不出来。
 */
class CommandHistoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("qq3_command_history", Context.MODE_PRIVATE)

    fun load(): List<RecentCommand> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val time = item.optLong("t", 0L)
                    val label = item.optString("l").takeIf { it.isNotBlank() } ?: continue
                    val outcome = CommandRecordOutcome.entries
                        .firstOrNull { it.name == item.optString("o") } ?: continue
                    if (time <= 0L) continue
                    add(RecentCommand(time, label.take(40), outcome))
                }
            }
                .sortedByDescending { it.timestampMillis }
                .take(RECENT_COMMAND_LIMIT)
        }.getOrDefault(emptyList())
    }

    fun save(commands: List<RecentCommand>) {
        val array = JSONArray()
        commands.take(RECENT_COMMAND_LIMIT).forEach { command ->
            array.put(
                JSONObject()
                    .put("t", command.timestampMillis)
                    .put("l", command.label)
                    .put("o", command.outcome.name)
            )
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_ITEMS).apply()
    }

    private companion object {
        const val KEY_ITEMS = "items"
    }
}
