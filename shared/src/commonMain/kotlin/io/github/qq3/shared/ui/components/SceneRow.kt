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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    val icon: IconKind,
    val title: String,
    val subtitle: String,
    val actions: List<ControlAction>,
    val accent: androidx.compose.ui.graphics.Color = QQ3Colors.QQBlue,
)

val defaultScenes: List<Scene> = listOf(
    Scene(
        id = "warm",
        icon = IconKind.Fire,
        title = "冬季暖车",
        subtitle = "关窗 + 开空调",
        actions = listOf(ControlAction.WINDOW_CLOSE, ControlAction.AIR_ON),
        accent = QQ3Colors.Warning,
    ),
    Scene(
        id = "cool",
        icon = IconKind.Snowflake,
        title = "夏季降温",
        subtitle = "关窗 + 开空调",
        actions = listOf(ControlAction.WINDOW_CLOSE, ControlAction.AIR_ON),
        accent = QQ3Colors.QQBlue,
    ),
    Scene(
        id = "secure",
        icon = IconKind.Lock,
        title = "离车上锁",
        subtitle = "关窗 + 锁车",
        actions = listOf(ControlAction.WINDOW_CLOSE, ControlAction.LOCK),
        accent = QQ3Colors.Success,
    ),
    Scene(
        id = "vent",
        icon = IconKind.Vent,
        title = "通风换气",
        subtitle = "四窗留缝",
        actions = listOf(ControlAction.WINDOW_VENT),
        accent = QQ3Colors.InkSecondary,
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
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .background(if (enabled) QQ3Colors.Card else QQ3Colors.CreamSoft)
                    .shadow(
                        elevation = 2.dp,
                        shape = RoundedCornerShape(QQ3Shapes.Small),
                        ambientColor = QQ3Colors.Ink.copy(alpha = 0.06f),
                        spotColor = QQ3Colors.Ink.copy(alpha = 0.08f),
                    )
                    .then(
                        if (enabled) Modifier.clickable(onClick = { onRun(scene) })
                        else Modifier
                    )
                    .padding(vertical = QQ3Spacing.sm, horizontal = 2.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    QQ3Icon(
                        scene.icon,
                        if (enabled) scene.accent else QQ3Colors.InkSecondary.copy(alpha = 0.4f),
                        size = 22.dp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        scene.title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (enabled) QQ3Colors.Ink else QQ3Colors.InkSecondary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        scene.subtitle,
                        fontSize = 9.sp,
                        color = QQ3Colors.InkSecondary,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
