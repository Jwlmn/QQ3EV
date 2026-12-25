package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class RecentCommandTest {
    @Test
    fun recordOutcomeMapsEveryCommandOutcome() {
        assertEquals(
            CommandRecordOutcome.Success,
            CommandOutcome.Success("s").recordOutcome(),
        )
        assertEquals(
            CommandRecordOutcome.Pending,
            CommandOutcome.Pending("s").recordOutcome(),
        )
        assertEquals(
            CommandRecordOutcome.Failed,
            CommandOutcome.Failed("s", "E", "reason").recordOutcome(),
        )
        assertEquals(
            CommandRecordOutcome.Uncertain,
            CommandOutcome.Uncertain("s", "network").recordOutcome(),
        )
    }

    @Test
    fun defaultsToPhoneSourceForLegacyConstruction() {
        val command = RecentCommand(1L, "上锁", CommandRecordOutcome.Success)
        assertEquals(CommandSource.PHONE, command.source)
        assertEquals(0L, command.id)
    }
}
