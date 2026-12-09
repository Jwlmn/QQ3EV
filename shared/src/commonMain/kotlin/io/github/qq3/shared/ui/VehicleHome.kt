package io.github.qq3.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.HeroCard
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.Scene
import io.github.qq3.shared.ui.components.SceneRow
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.StatusGrid
import io.github.qq3.shared.ui.components.defaultScenes
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 车辆主页。
 *
 * 信息优先级：Hero（一眼看全）→ 控制（高频操作）→ 场景（组合动作）→ 状态（详情）。
 * 状态网格默认折叠，避免把控制按钮挤到折叠线以下。
 */
@Composable
fun VehicleHome(
    vehicle: Vehicle,
    snapshot: VehicleSnapshot,
    carImageBytes: ByteArray?,
    busy: Boolean,
    loading: Boolean,
    message: String?,
    nowMillis: Long,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onScene: (Scene) -> Unit,
    onAction: (ControlAction) -> Unit,
) {
    var statusExpanded by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.sm))

        TopBar(
            vehicle = vehicle,
            online = snapshot.online,
            loading = loading,
            onRefresh = onRefresh,
            onLogout = onLogout,
        )

        HeroCard(
            snapshot = snapshot,
            carImageBytes = carImageBytes,
            nowMillis = nowMillis,
        )

        // ---- 控制优先：高频操作前置 ----
        SectionTitle("远程控制")
        ControlSection(
            snapshot = snapshot,
            busy = busy,
            enabled = true,
            onAction = onAction,
        )

        // ---- 场景 ----
        SectionTitle("快捷场景")
        SceneRow(
            scenes = defaultScenes,
            enabled = !busy,
            onRun = onScene,
        )

        // ---- 状态（可折叠）----
        StatusHeader(expanded = statusExpanded, onToggle = { statusExpanded = !statusExpanded })
        // 注意：不用 AnimatedVisibility + expandVertically。
        // 在 verticalScroll 的 Column 内，高度动画从 0 扩展时滚动容器不会重新测量，
        // 会导致内容不可见。改为条件渲染 + 淡入。
        if (statusExpanded) {
            androidx.compose.animation.AnimatedVisibility(
                visibleState = remember { androidx.compose.animation.core.MutableTransitionState(true) },
                enter = fadeIn(tween(180)),
            ) {
                StatusGrid(snapshot)
            }
        }

        message?.let {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .background(QQ3Colors.QQBlueSoft)
                    .padding(QQ3Spacing.md),
            ) {
                Text(it, fontSize = 12.sp, color = QQ3Colors.QQBlueDark)
            }
        }

        Text(
            "非官方客户端 · 仅用于本人车辆 · 指令不会自动重发",
            fontSize = 10.sp,
            color = QQ3Colors.InkSecondary,
            modifier = Modifier.fillMaxWidth().padding(vertical = QQ3Spacing.md),
        )
    }
}

@Composable
private fun StatusHeader(expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "chevron",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Chip))
            .clickable(onClick = onToggle)
            .padding(vertical = QQ3Spacing.sm, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "车辆状态",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = QQ3Colors.InkSecondary,
        )
        Spacer(Modifier.weight(1f))
        QQ3Icon(
            IconKind.ChevronDown,
            QQ3Colors.InkSecondary,
            size = 18.dp,
            modifier = Modifier.rotate(rotation),
        )
    }
}

@Composable
private fun TopBar(
    vehicle: Vehicle,
    online: Boolean?,
    loading: Boolean,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    // name 是用户在官方 App 里给车取的名字（如「腾讯QQ3」），
                    // 应优先展示——这是用户的个性化设置，不要用车型名覆盖。
                    vehicle.name ?: vehicle.model ?: "我的 QQ3",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = QQ3Colors.Ink,
                )
                Spacer(Modifier.size(6.dp))
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when (online) {
                                true -> QQ3Colors.Success
                                else -> QQ3Colors.Neutral
                            }
                        ),
                )
            }
            Text(
                text = when (online) {
                    true -> "在线 · ${vehicle.maskedVin}"
                    false -> "离线 · ${vehicle.maskedVin}"
                    null -> vehicle.maskedVin
                },
                fontSize = 11.sp,
                color = QQ3Colors.InkSecondary,
            )
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onRefresh, enabled = !loading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QQ3Icon(
                    IconKind.Refresh,
                    if (loading) QQ3Colors.InkSecondary else QQ3Colors.QQBlue,
                    size = 16.dp,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    if (loading) "刷新中" else "刷新",
                    fontSize = 13.sp,
                    color = if (loading) QQ3Colors.InkSecondary else QQ3Colors.QQBlue,
                )
            }
        }
        TextButton(onClick = onLogout) {
            Text("退出", fontSize = 13.sp, color = QQ3Colors.InkSecondary)
        }
    }
}
