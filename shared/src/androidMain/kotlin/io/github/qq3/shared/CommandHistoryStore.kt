package io.github.qq3.shared

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
/**
 * 指令历史的本地持久化（SQLite）。
 *
 * 早期实现是 SharedPreferences 里的一段 JSON 数组，只保留最近 20 条。
 * 现在改为与行程记录一致的本地库：全量累积、按时间倒序分页读取，
 * 「我的」页卡片只展示最近 [COMMAND_HISTORY_CARD_LIMIT] 条。
 *
 * 保存时间、动作名、结果、来源与（失败时的）原因文案，不保存任何凭据、车辆标识或服务端原始回执。
 *
 * 所有写入都走 `INSERT`（不做「读列表 → 整段写回」），因此手机界面与
 * 手环桥接服务同时记录时不会互相覆盖。跨实例的写入由同一把进程级锁串行，
 * 写入成功后通过 [changes] 通知界面刷新。
 */
class CommandHistoryStore(context: Context) {

    private val appContext = context.applicationContext

    private val helper = object : SQLiteOpenHelper(
        appContext, DB_NAME, null, DB_VERSION,
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            STATEMENTS.forEach { db.execSQL(it) }
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // v1 → v2：增加原因列。CREATE IF NOT EXISTS 不会给已有的表补列，
            // 必须显式 ALTER；旧记录的原因默认为空串，界面上不显示图标。
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE $TABLE ADD COLUMN reason TEXT NOT NULL DEFAULT ''")
            }
        }
    }

    init {
        // 旧版 SharedPreferences 数据只迁移一次；没有旧数据时不打开数据库。
        synchronized(lock) { migrateLegacyLocked() }
    }

    /**
     * 追加一条记录，返回数据库行 id（失败返回 -1）。
     *
     * @param timestampMillis 记录时间；默认取当前时间
     */
    fun append(
        label: String,
        outcome: CommandRecordOutcome,
        source: CommandSource = CommandSource.PHONE,
        timestampMillis: Long = System.currentTimeMillis(),
        reason: String = "",
    ): Long {
        val cleanLabel = label.trim().take(MAX_LABEL_LENGTH)
        if (cleanLabel.isEmpty() || timestampMillis <= 0L) return -1L
        val cleanReason = reason.sanitizeReason()
        val id = synchronized(lock) {
            runCatching {
                migrateLegacyLocked()
                val values = ContentValues().apply {
                    put("ts", timestampMillis)
                    put("label", cleanLabel)
                    put("outcome", outcome.name)
                    put("source", source.name)
                    put("reason", cleanReason)
                }
                helper.writableDatabase.insert("command_history", null, values)
            }.getOrDefault(-1L)
        }
        if (id > 0L) notifyChanged()
        return id
    }

    /**
     * 回填某一行的最终结果（穿戴端两段回执：先受理，后补最终结果）。
     *
     * @param reason 最终结果对应的原因；null 表示沿用该行已有的原因
     */
    fun updateOutcome(id: Long, outcome: CommandRecordOutcome, reason: String? = null) {
        if (id <= 0L) return
        val updated = synchronized(lock) {
            runCatching {
                migrateLegacyLocked()
                val values = ContentValues().apply {
                    put("outcome", outcome.name)
                    if (reason != null) put("reason", reason.sanitizeReason())
                }
                helper.writableDatabase.update(
                    "command_history",
                    values,
                    "id = ?",
                    arrayOf(id.toString()),
                )
            }.getOrDefault(0)
        }
        if (updated > 0) notifyChanged()
    }

    /** 最近 [limit] 条（按时间倒序），供「我的」页卡片使用。 */
    fun loadRecent(limit: Int = COMMAND_HISTORY_CARD_LIMIT): List<RecentCommand> {
        val safeLimit = limit.coerceIn(1, MAX_LIMIT)
        return synchronized(lock) {
            runCatching {
                migrateLegacyLocked()
                helper.readableDatabase.rawQuery(
                    "SELECT $COLUMNS FROM command_history " +
                        "ORDER BY ts DESC, id DESC LIMIT ?",
                    arrayOf(safeLimit.toString()),
                ).use { c -> readRows(c) }
            }.getOrDefault(emptyList())
        }
    }

    /**
     * 键集分页读取：从 [before] 之后（更早）开始取一页。
     *
     * 用 `(ts, id)` 作游标而不是 OFFSET：新指令从顶部插入时 OFFSET 会整体后移，
     * 导致「加载更多」重复或漏掉记录。
     *
     * @param before 当前已加载的最后一条；null 表示从最新一条开始
     */
    fun loadPage(
        before: RecentCommand? = null,
        limit: Int = COMMAND_HISTORY_PAGE_SIZE,
    ): CommandHistoryPageResult {
        val safeLimit = limit.coerceIn(1, MAX_LIMIT)
        return synchronized(lock) {
            runCatching {
                migrateLegacyLocked()
                val db = helper.readableDatabase
                val rows = if (before == null) {
                    db.rawQuery(
                        "SELECT $COLUMNS FROM command_history " +
                            "ORDER BY ts DESC, id DESC LIMIT ?",
                        arrayOf((safeLimit + 1).toString()),
                    ).use { c -> readRows(c) }
                } else {
                    db.rawQuery(
                        "SELECT $COLUMNS FROM command_history " +
                            "WHERE ts < ? OR (ts = ? AND id < ?) " +
                            "ORDER BY ts DESC, id DESC LIMIT ?",
                        arrayOf(
                            before.timestampMillis.toString(),
                            before.timestampMillis.toString(),
                            before.id.toString(),
                            (safeLimit + 1).toString(),
                        ),
                    ).use { c -> readRows(c) }
                }
                CommandHistoryPageResult(
                    items = rows.take(safeLimit),
                    hasMore = rows.size > safeLimit,
                )
            }.getOrDefault(CommandHistoryPageResult(emptyList(), false))
        }
    }

    /** 指令总数（卡片上的「共 N 条」与列表页副标题）。 */
    fun count(): Int = synchronized(lock) {
        runCatching {
            migrateLegacyLocked()
            helper.readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM command_history", null,
            ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        }.getOrDefault(0)
    }

    /** 清空全部指令历史（退出登录 / 手动清除）。 */
    fun clear() {
        synchronized(lock) {
            runCatching {
                helper.writableDatabase.delete("command_history", null, null)
                legacyPrefs.edit().remove(LEGACY_KEY).apply()
            }
        }
        notifyChanged()
    }

    /**
     * 把旧版 SharedPreferences 里的 20 条记录迁移进数据库。
     *
     * 旧数据没有来源字段，统一按「手机」处理。迁移成功后删除旧 key，
     * 避免下次启动重复插入；损坏的条目直接跳过。
     */
    private fun migrateLegacyLocked() {
        val raw = legacyPrefs.getString(LEGACY_KEY, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val time = item.optLong("t", 0L)
                    val label = item.optString("l").takeIf { it.isNotBlank() } ?: continue
                    val outcome = CommandRecordOutcome.entries
                        .firstOrNull { it.name == item.optString("o") } ?: continue
                    if (time <= 0L) continue
                    val values = ContentValues().apply {
                        put("ts", time)
                        put("label", label.take(MAX_LABEL_LENGTH))
                        put("outcome", outcome.name)
                        put("source", CommandSource.PHONE.name)
                    }
                    db.insert("command_history", null, values)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            legacyPrefs.edit().remove(LEGACY_KEY).apply()
        }
    }

    private fun readRows(c: Cursor): List<RecentCommand> {
        val out = ArrayList<RecentCommand>(c.count)
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val ts = c.getLong(1)
            val label = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
            val outcome = CommandRecordOutcome.entries
                .firstOrNull { it.name == c.getString(3) } ?: continue
            val source = CommandSource.entries
                .firstOrNull { it.name == c.getString(4) } ?: CommandSource.PHONE
            if (ts <= 0L) continue
            val reason = c.getString(5).orEmpty()
            out += RecentCommand(
                timestampMillis = ts,
                label = label.take(MAX_LABEL_LENGTH),
                outcome = outcome,
                source = source,
                reason = reason,
                id = id,
            )
        }
        return out
    }

    private val legacyPrefs get() = appContext
        .getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)

    companion object {
        private const val DB_NAME = "qq3_commands.db"
        private const val DB_VERSION = 2
        private const val TABLE = "command_history"
        private const val COLUMNS = "id, ts, label, outcome, source, reason"
        private const val MAX_LABEL_LENGTH = 40
        private const val MAX_LIMIT = 1000
        private const val LEGACY_PREFS = "qq3_command_history"
        private const val LEGACY_KEY = "items"

        private val STATEMENTS: List<String> = listOf(
            """
            CREATE TABLE IF NOT EXISTS $TABLE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                label TEXT NOT NULL,
                outcome TEXT NOT NULL,
                source TEXT NOT NULL,
                reason TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS idx_command_history_ts " +
                "ON $TABLE (ts DESC, id DESC)",
        )

        /** 所有实例共用同一把锁：手机界面与穿戴桥接服务可能各持一个实例。 */
        private val lock = Any()

        private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

        /**
         * 指令历史变更通知。
         *
         * 手环桥接服务与手机界面在同一进程内，写入后界面据此刷新卡片与列表；
         * `extraBufferCapacity = 64` 保证没有订阅者时也不会阻塞写入，
         * 且连续多条指令到达时界面刷新不会因为缓冲满而漏掉通知。
         */
        val changes: SharedFlow<Unit> = _changes.asSharedFlow()

        private fun notifyChanged() {
            _changes.tryEmit(Unit)
        }
    }
}
