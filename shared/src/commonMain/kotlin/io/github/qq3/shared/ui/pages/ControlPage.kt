package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.EntryRow
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 远程控制页：6 个控制动作 + 电量管理入口。
 *
 * 首页只留入口，实际操作都在这里完成。
 *
 * 曾经有「快捷场景」区块（暖车/降温/离车上锁/通风），
 * 但它们只是把已有动作两两组合，单独占一行却没有任何新能力，
 * 与「6 个控制动作」的信息量重叠，因此移除。
 */
@Composable
fun ControlPage(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    onAction: (ControlAction) -> Unit,
    onOpenBattery: () -> Unit,
    batterySummary: String,
    onOpenAir: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        // 区块之间拉开到 lg：留白把"组"分开，比细线或大标题都轻
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.lg),
    ) {
        // Tab 根页不设大标题——底部导航已标明所在页，标题占空间无信息量

        SectionTitle("常用操作")
        ControlSection(
            snapshot = snapshot,
            busy = busy,
            enabled = true,
            onAction = onAction,
            onOpenAir = onOpenAir,
        )

        SectionTitle("电量")
        EntryRow(
            icon = IconKind.Plug,
            title = "电量管理",
            summary = batterySummary,
            onClick = onOpenBattery,
        )
        Spacer(Modifier.height(QQ3Spacing.xs))

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}
