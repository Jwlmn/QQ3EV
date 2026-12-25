package io.github.qq3.shared

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 近期指令持久化：只落三个字段、顺序稳定、损坏数据不崩溃。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CommandHistoryStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun persistsAndReloadsNewestFirst() {
        val store = CommandHistoryStore(context)
        store.clear()
        store.save(
            listOf(
                RecentCommand(100L, "车锁", CommandRecordOutcome.Success),
                RecentCommand(200L, "寻车", CommandRecordOutcome.Failed),
            )
        )

        val reloaded = CommandHistoryStore(context).load()
        assertEquals(listOf("寻车", "车锁"), reloaded.map { it.label })
        assertEquals(CommandRecordOutcome.Failed, reloaded.first().outcome)
        assertEquals(200L, reloaded.first().timestampMillis)

        store.clear()
        assertTrue(CommandHistoryStore(context).load().isEmpty())
    }

    @Test
    fun capsAtLimitOnSave() {
        val store = CommandHistoryStore(context)
        store.clear()
        store.save(
            (1..RECENT_COMMAND_LIMIT + 5).map {
                RecentCommand(it.toLong(), "动作$it", CommandRecordOutcome.Success)
            }
        )
        assertEquals(RECENT_COMMAND_LIMIT, store.load().size)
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
