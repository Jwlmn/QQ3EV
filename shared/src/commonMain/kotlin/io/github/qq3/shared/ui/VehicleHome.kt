package io.github.qq3.shared.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.ControlSection
import io.github.qq3.shared.ui.components.HeroCard
import io.github.qq3.shared.ui.components.Scene
import io.github.qq3.shared.ui.components.SceneRow
import io.github.qq3.shared.ui.components.SectionTitle
import io.github.qq3.shared.ui.components.StatusGrid
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 车辆主页。
 *
 * 布局自上而下：顶栏 → Hero 车图卡 → 场景 → 控制 → 状态 → 底部提示。
 * 所有数据都可能为 null，未知一律显示「—」。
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
    onAction: (io.github.qq3.shared.ControlAction) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Cream)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        Spacer(Modifier.height(QQ3Spacing.sm))

        // ---- 顶栏 ----
        TopBar(
            vehicle = vehicle,
            online = snapshot.online,
            loading = loading,
            onRefresh = onRefresh,
            onLogout = onLogout,
        )

        // ---- Hero ----
        HeroCard(
            snapshot = snapshot,
            carImageBytes = carImageBytes,
            nowMillis = nowMillis,
        )

        // ---- 场景 ----
        SectionTitle("快捷场景")
        SceneRow(
            scenes = io.github.qq3.shared.ui.components.defaultScenes,
            enabled = !busy,
            onRun = onScene,
        )

        // ---- 控制 ----
        SectionTitle("远程控制")
        ControlSection(
            snapshot = snapshot,
            busy = busy,
            enabled = true,
            onAction = onAction,
        )

        // ---- 状态 ----
        StatusGrid(snapshot)

        // ---- 消息 ----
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
                                false -> QQ3Colors.Neutral
                                null -> QQ3Colors.Neutral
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
            Text(if (loading) "刷新中" else "刷新", fontSize = 13.sp, color = QQ3Colors.QQBlue)
        }
        TextButton(onClick = onLogout) {
            Text("退出", fontSize = 13.sp, color = QQ3Colors.InkSecondary)
        }
    }
}
