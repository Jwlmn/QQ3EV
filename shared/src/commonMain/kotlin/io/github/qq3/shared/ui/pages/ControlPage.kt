package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.Scene
import io.github.qq3.shared.ui.components.SceneRow
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.defaultScenes
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 远程控制页：6 个控制动作 + 4 个快捷场景。
 *
 * 首页只留入口，实际操作都在这里完成。
 */
@Composable
fun ControlPage(
    snapshot: VehicleSnapshot,
    busy: Boolean,
    message: String?,
    onBack: () -> Unit,
    onAction: (ControlAction) -> Unit,
    onScene: (Scene) -> Unit,
    onOpenCharge: () -> Unit,
    chargeSummary: String,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        PageTopBar(
            title = "远程控制",
            subtitle = when (snapshot.online) {
                true -> "车辆在线"
                false -> "车辆离线，指令可能无响应"
                null -> "在线状态未知"
            },
            onBack = onBack,
        )

        SectionTitle("常用操作")
        ControlSection(
            snapshot = snapshot,
            busy = busy,
            enabled = true,
            onAction = onAction,
        )

        SectionTitle("快捷场景")
        SceneRow(
            scenes = defaultScenes,
            enabled = !busy,
            onRun = onScene,
        )

        SectionTitle("充电")
        io.github.qq3.shared.ui.components.EntryRow(
            icon = io.github.qq3.shared.ui.components.IconKind.Plug,
            title = "充电预约",
            summary = chargeSummary,
            onClick = onOpenCharge,
        )

        message?.let {
            Text(
                it,
                fontSize = 12.sp,
                color = QQ3Colors.QQBlueDark,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(QQ3Spacing.xl))
    }
}
