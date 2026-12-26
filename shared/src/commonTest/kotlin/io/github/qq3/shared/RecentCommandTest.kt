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
    fun recordReasonKeepsFailureAndUncertainOnly() {
        assertEquals("", CommandOutcome.Success("s").recordReason())
        assertEquals("", CommandOutcome.Pending("s").recordReason())
        // 失败：与提示条同一句翻译；已知码附服务端说明
        assertEquals(
            "车辆已启动，无法远程执行。请熄火锁车后再试（服务端说明：车辆已启动）",
            CommandOutcome.Failed("s", "95", "车辆已启动").recordReason(),
        )
        // 结果未知：保留底层说明
        assertEquals("timeout", CommandOutcome.Uncertain("s", " timeout ").recordReason())
    }

    @Test
    fun reasonIsTruncatedBeforeSaving() {
        val long = "x".repeat(COMMAND_REASON_MAX_LENGTH + 50)
        assertEquals(COMMAND_REASON_MAX_LENGTH, CommandOutcome.Uncertain("s", long).recordReason().length)
    }

    @Test
    fun defaultsToPhoneSourceForLegacyConstruction() {
        val command = RecentCommand(1L, "上锁", CommandRecordOutcome.Success)
        assertEquals(CommandSource.PHONE, command.source)
        assertEquals(0L, command.id)
        assertEquals("", command.reason)
    }
}
