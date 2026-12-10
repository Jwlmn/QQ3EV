package io.github.qq3.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Glass
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 提示类型，决定配色 */
enum class ToastKind {
    /** 操作成功 */
    Success,

    /** 一般信息 */
    Info,

    /** 失败或需要用户注意 */
    Error,
}

/**
 * 浮动提示条：液态玻璃材质。
 *
 * 参照 element-plus 的 Message：顶部浮出、自动消失、不阻挡操作。
 * 与页面内联文案不同，它不占据布局空间，因此不会挤压内容。
 *
 * 为什么用玻璃：Toast 是纯粹的瞬时浮层，背后永远是正在变化的内容，
 * 玻璃能让它「悬」在界面之上而不是盖一张白纸；同时玻璃的浅色底
 * 保证了近黑文字始终可读。
 *
 * 失败态额外叠一层浅红底：玻璃本身是中性的，语义只能靠颜色补足。
 */
@OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
@Composable
fun Toast(
    text: String?,
    kind: ToastKind,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val visible = text != null

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { -it / 2 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 2 },
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(QQ3Shapes.Button)
        val style = QQ3Glass.toastStyle()
        val fg = when (kind) {
            ToastKind.Success -> QQ3Colors.Success
            ToastKind.Info -> QQ3Colors.Ink
            ToastKind.Error -> QQ3Colors.Danger
        }
        Row(
            Modifier
                .widthIn(max = 420.dp)
                .clip(shape)
                .hazeGlass(input = HazeInput.Sources(hazeState), style = style)
                .hairlineBorder(shape)
                // 语义底：成功/失败各叠一层极浅的语义色，玻璃负责质感、颜色负责语义
                .background(
                    when (kind) {
                        ToastKind.Success -> QQ3Colors.Success.copy(alpha = 0.10f)
                        ToastKind.Info -> Color.Transparent
                        ToastKind.Error -> QQ3Colors.Danger.copy(alpha = 0.10f)
                    }
                )
                .padding(horizontal = QQ3Spacing.md, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text.orEmpty(),
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = fg,
            )
        }
    }
}

/**
 * 根据文案推断提示类型。
 *
 * 简单启发式：含「失败」「错误」「无法」「不确定」视为错误，
 * 含「已」「成功」视为成功，其余为信息。
 * 避免调用方到处传类型，减少改动面。
 */
fun inferToastKind(text: String): ToastKind = when {
    text.contains("失败") || text.contains("错误") || text.contains("无法") ||
        text.contains("不确定") || text.contains("超时") -> ToastKind.Error
    text.startsWith("已") || text.contains("成功") || text.contains("完成") -> ToastKind.Success
    else -> ToastKind.Info
}
