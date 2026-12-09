package io.github.qq3.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing

/**
 * 场景卡：把多个车控组合成一次点击。
 *
 * QQ3 可用的动作只有 7 个，单靠按钮会显得单调。
 * 场景卡把「开空调 + 关窗」这类常用组合收成一个动作，
 * 既填补界面，也贴合真实使用习惯。
 */
data class Scene(
    val id: String,
    val emoji: String,
    val title: String,
    val subtitle: String,
    val actions: List<ControlAction>,
)

val defaultScenes: List<Scene> = listOf(
    Scene(
        id = "warm",
        emoji = "🔥",
        title = "冬季暖车",
        subtitle = "关窗 + 开空调",
        actions = listOf(ControlAction.WINDOW_CLOSE, ControlAction.AIR_ON),
    ),
    Scene(
        id = "cool",
        emoji = "❄️",
        title = "夏季降温",
        subtitle = "关窗 + 开空调",
        actions = listOf(ControlAction.WINDOW_CLOSE, ControlAction.AIR_ON),
    ),
    Scene(
        id = "secure",
        emoji = "🔐",
        title = "离车上锁",
        subtitle = "关窗 + 锁车",
        actions = listOf(ControlAction.WINDOW_CLOSE, ControlAction.LOCK),
    ),
    Scene(
        id = "vent",
        emoji = "💨",
        title = "通风换气",
        subtitle = "四窗留缝",
        actions = listOf(ControlAction.WINDOW_VENT),
    ),
)

@Composable
fun SceneRow(
    scenes: List<Scene>,
    enabled: Boolean,
    onRun: (Scene) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
    ) {
        scenes.take(4).forEach { scene ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(QQ3Shapes.Chip))
                    .background(if (enabled) QQ3Colors.Card else QQ3Colors.CreamSoft)
                    .then(
                        if (enabled) {
                            Modifier.clickable(onClick = { onRun(scene) })
                        } else Modifier
                    )
                    .padding(vertical = QQ3Spacing.sm, horizontal = 4.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(scene.emoji, fontSize = 20.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        scene.title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (enabled) QQ3Colors.Ink else QQ3Colors.InkSecondary,
                        maxLines = 1,
                    )
                    Text(
                        scene.subtitle,
                        fontSize = 9.sp,
                        color = QQ3Colors.InkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 单个控制按钮：大图标 + 文字。
 *
 * [active] 用于表达"当前已处于该状态"（如空调已开），
 * 让用户不用读文字也能判断状态。
 */
@Composable
fun ControlButton(
    emoji: String,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val bg = when {
        !enabled -> QQ3Colors.CreamSoft
        active -> QQ3Colors.QQBlueSoft
        else -> QQ3Colors.Card
    }
    val fg = when {
        !enabled -> QQ3Colors.InkSecondary.copy(alpha = 0.5f)
        active -> QQ3Colors.QQBlueDark
        danger -> QQ3Colors.Danger
        else -> QQ3Colors.Ink
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(QQ3Shapes.Button))
            .background(bg)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = QQ3Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 24.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
            )
        }
    }
}
