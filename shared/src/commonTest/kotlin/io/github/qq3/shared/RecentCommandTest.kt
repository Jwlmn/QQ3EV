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
        // 结果未知：SDK 内部文案按类别翻译，穿戴来源点明是手机端的问题
        assertEquals(
            "网络异常，请检查网络后重试",
            CommandOutcome.Uncertain("s", "Chery SDK: uncertain").recordReason(),
        )
        assertEquals(
            "手机端处理失败：网络异常，指令未能送达",
            CommandOutcome.Uncertain("s", "Chery SDK: uncertain").recordReason(CommandSource.WEAR),
        )
        assertEquals(
            "手机端等待回执超时，结果未知",
            CommandOutcome.Uncertain("s", "Chery SDK: timeout").recordReason(CommandSource.WEAR),
        )
        // 非 SDK 文案（如 WearBridge 兜底写的）原样保留
        assertEquals("手机端处理失败", "手机端处理失败".toUncertainReason(CommandSource.WEAR))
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
