package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentCommandTest {
    private fun cmd(at: Long, label: String = "车锁") =
        RecentCommand(at, label, CommandRecordOutcome.Success)

    @Test
    fun newestFirstAndOldestDropped() {
        val existing = (1..RECENT_COMMAND_LIMIT).map { cmd(it.toLong(), "旧$it") }
        val updated = existing.withRecentCommand(cmd(999L, "新指令"))

        assertEquals(RECENT_COMMAND_LIMIT, updated.size)
        assertEquals("新指令", updated.first().label)
        // 最老的一条被挤出上限
        assertTrue(updated.none { it.label == "旧1" })
    }

    @Test
    fun outOfOrderInputStillSortedByTime() {
        val updated = listOf(cmd(10L, "十"), cmd(30L, "三十"))
            .withRecentCommand(cmd(20L, "二十"))
        assertEquals(listOf("三十", "二十", "十"), updated.map { it.label })
    }
}
