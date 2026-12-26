package io.github.qq3.shared

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 指令历史本地库：全量持久化、来源区分、分页、结果回填、旧数据迁移。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CommandHistoryStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @BeforeTest
    fun cleanup() {
        CommandHistoryStore(context).clear()
    }

    @Test
    fun keepsMoreThanTwentyAndCardShowsLatestThree() {
        val store = CommandHistoryStore(context)
        (1..25).forEach { i ->
            store.append(
                label = "动作$i",
                outcome = CommandRecordOutcome.Success,
                timestampMillis = i.toLong(),
            )
        }

        assertEquals(25, store.count())
        // 卡片只取最近 3 条
        val recent = store.loadRecent()
        assertEquals(listOf("动作25", "动作24", "动作23"), recent.map { it.label })
        assertEquals(COMMAND_HISTORY_CARD_LIMIT, recent.size)

        // 完整读取仍按时间倒序，不被 20 条上限截断
        val all = store.loadRecent(limit = 100)
        assertEquals(25, all.size)
        assertEquals("动作25", all.first().label)
        assertEquals("动作1", all.last().label)
    }

    @Test
    fun persistsSourceAcrossInstances() {
        val store = CommandHistoryStore(context)
        store.append("上锁", CommandRecordOutcome.Success, CommandSource.PHONE, 100L)
        store.append("空调 25℃", CommandRecordOutcome.Pending, CommandSource.WEAR, 200L)

        val reloaded = CommandHistoryStore(context).loadRecent()
        assertEquals(listOf("空调 25℃", "上锁"), reloaded.map { it.label })
        assertEquals(CommandSource.WEAR, reloaded[0].source)
        assertEquals(CommandSource.PHONE, reloaded[1].source)
        assertEquals(CommandRecordOutcome.Pending, reloaded[0].outcome)
    }

    @Test
    fun keysetPaginationHasNoDuplicatesOrGaps() {
        val store = CommandHistoryStore(context)
        (1..55).forEach { i ->
            store.append("动作$i", CommandRecordOutcome.Success, timestampMillis = i.toLong())
        }

        val first = store.loadPage(before = null, limit = 50)
        assertEquals(50, first.items.size)
        assertTrue(first.hasMore)

        val second = store.loadPage(before = first.items.last(), limit = 50)
        assertEquals(5, second.items.size)
        assertFalse(second.hasMore)

        val combined = (first.items + second.items).map { it.label }
        assertEquals(55, combined.distinct().size)
        assertEquals("动作55", combined.first())
        assertEquals("动作1", combined.last())
    }

    @Test
    fun storesAndReloadsReason() {
        val store = CommandHistoryStore(context)
        store.append("上锁", CommandRecordOutcome.Success, timestampMillis = 100L)
        store.append(
            "车窗关闭",
            CommandRecordOutcome.Failed,
            timestampMillis = 200L,
            reason = " 车辆已启动，无法执行 ",
        )

        val rows = CommandHistoryStore(context).loadRecent()
        assertEquals("车窗关闭", rows[0].label)
        assertEquals("车辆已启动，无法执行", rows[0].reason)
        assertEquals("", rows[1].reason)
    }

    @Test
    fun updateOutcomeBackfillsReason() {
        val store = CommandHistoryStore(context)
        val id = store.append("寻车", CommandRecordOutcome.Pending, CommandSource.WEAR, 100L)

        store.updateOutcome(id, CommandRecordOutcome.Failed, "车门未上锁")
        // 之后只改结果、不传原因：沿用已有原因
        store.updateOutcome(id, CommandRecordOutcome.Uncertain)

        val row = CommandHistoryStore(context).loadRecent().first()
        assertEquals(CommandRecordOutcome.Uncertain, row.outcome)
        assertEquals("车门未上锁", row.reason)
    }

    @Test
    fun upgradesVersionOneDatabaseKeepingOldRows() {
        // 手工造一个 v1 的库：没有 reason 列，且已有一条旧记录
        // @BeforeTest 的 clear() 已按 v2 建好了库，先删掉再手工造一个 v1 的库
        context.deleteDatabase("qq3_commands.db")
        val dbFile = context.getDatabasePath("qq3_commands.db")
        dbFile.parentFile?.mkdirs()
        val old = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        old.execSQL(
            "CREATE TABLE command_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, " +
                "label TEXT NOT NULL, outcome TEXT NOT NULL, source TEXT NOT NULL)",
        )
        old.execSQL("INSERT INTO command_history (ts, label, outcome, source) VALUES (100, '上锁', 'Failed', 'PHONE')")
        old.version = 1
        old.close()

        val id = CommandHistoryStore(context)
            .append("寻车", CommandRecordOutcome.Failed, CommandSource.WEAR, 200L, reason = "车辆已启动")
        assertTrue(id > 0L)

        val rows = CommandHistoryStore(context).loadRecent(10)
        assertEquals(listOf("寻车", "上锁"), rows.map { it.label })
        assertEquals("车辆已启动", rows[0].reason)
        assertEquals("", rows[1].reason, "升级前的记录没有原因，应为空串而不是崩溃")
    }

    @Test
    fun updateOutcomeBackfillsSameRow() {
        val store = CommandHistoryStore(context)
        val id = store.append("寻车", CommandRecordOutcome.Pending, CommandSource.WEAR, 100L)
        assertTrue(id > 0L)

        store.updateOutcome(id, CommandRecordOutcome.Success)

        val rows = CommandHistoryStore(context).loadRecent()
        assertEquals(1, rows.size)
        assertEquals(CommandRecordOutcome.Success, rows.first().outcome)
        assertEquals(id, rows.first().id)
    }

    @Test
    fun migratesLegacySharedPreferencesOnce() {
        val legacy = context.getSharedPreferences("qq3_command_history", Context.MODE_PRIVATE)
        legacy.edit()
            .putString(
                "items",
                """[{"t":200,"l":"寻车","o":"Failed"},{"t":100,"l":"车锁","o":"Success"}]""",
            )
            .commit()

        val store = CommandHistoryStore(context)
        val rows = store.loadRecent()
        assertEquals(listOf("寻车", "车锁"), rows.map { it.label })
        assertEquals(CommandSource.PHONE, rows[0].source)
        assertEquals(CommandRecordOutcome.Failed, rows[0].outcome)
        assertNull(legacy.getString("items", null))

        // 再建一个实例不应重复迁移
        assertEquals(2, CommandHistoryStore(context).count())
    }

    @Test
    fun clearRemovesEverything() {
        val store = CommandHistoryStore(context)
        store.append("上锁", CommandRecordOutcome.Success, timestampMillis = 100L)
        store.clear()
        assertEquals(0, store.count())
        assertTrue(store.loadRecent().isEmpty())
        assertFalse(store.loadPage().hasMore)
    }

    @Test
    fun commandTimeShowsTimeTodayAndDateForOlderRecords() {
        val now = System.currentTimeMillis()
        assertTrue(
            Regex("""\d{2}:\d{2}""").matches(formatCommandTime(now, now)),
            "当天记录只显示 HH:mm",
        )
        assertTrue(
            Regex("""\d{2}-\d{2} \d{2}:\d{2}""")
                .matches(formatCommandTime(now - 2 * 24 * 60 * 60 * 1000L, now)),
            "跨天记录显示 MM-dd HH:mm",
        )
    }
}
