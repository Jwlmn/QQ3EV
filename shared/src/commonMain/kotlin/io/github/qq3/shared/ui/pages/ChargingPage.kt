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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.BatteryCard
import io.github.qq3.shared.ui.components.ChargeScheduleCard
import io.github.qq3.shared.ui.components.GlassIconButton
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.SurfaceCard
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 充电与续航二级页：电量明细 + 预约充电。
 *
 * 立即充电/停止充电在 QQ3 上被服务端以 `A08980` 拒绝（见 README 已知限制），
 * 因此这里不提供启停按钮，只保留实车验证过的预约充电。
 */
@Composable
fun ChargingPage(
    snapshot: VehicleSnapshot,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    chargeDraft: ChargeSchedule?,
    chargeDraftDirty: Boolean,
    chargeSaving: Boolean,
    onChargeDraftChange: (ChargeSchedule) -> Unit,
    onSaveChargeSchedule: () -> Unit,
) {
    QQ3PullRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = QQ3Spacing.md)
                .padding(bottom = QQ3Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
        ) {
            PageTopBar(
                title = "充电与续航",
                subtitle = "电量、续航与预约充电",
                onBack = onBack,
                showBack = false,
                trailing = {
                    GlassIconButton(
                        icon = IconKind.Refresh,
                        contentDescription = "刷新充电状态",
                        onClick = onRefresh,
                        enabled = !refreshing,
                        tint = QQ3Colors.Accent,
                    )
                },
            )

            BatteryCard(snapshot = snapshot)

            ChargeScheduleCard(
                draft = chargeDraft,
                busy = chargeSaving,
                dirty = chargeDraftDirty,
                onDraftChange = onChargeDraftChange,
                onSave = onSaveChargeSchedule,
            )

            SurfaceCard(glass = false) {
                Text(
                    "说明",
                    fontSize = QQ3Type.Label,
                    fontWeight = FontWeight.SemiBold,
                    color = QQ3Colors.Ink,
                )
                Spacer(Modifier.height(QQ3Spacing.sm))
                Text(
                    "QQ3 服务端当前未开放立即充电/停止充电权限，因此只提供预约充电。",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
                Spacer(Modifier.height(QQ3Spacing.xs))
                Text(
                    "预约保存会整条替换服务端计划；关闭预约不等于停止正在进行的充电。",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }
    }
}
