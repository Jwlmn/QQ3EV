package io.github.qq3.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 应用锁锁屏层。
 *
 * 盖住整个 App（含登录页与弹窗），背景点击全部吞掉，避免透过锁屏操作内容。
 * 进入组合后等 Activity RESUMED 自动拉起一次系统验证；用户取消后不自动重试，
 * 由「解锁」按钮手动重试，避免系统弹窗反复弹出。
 */
@Composable
internal fun AppLockScreen(
    busy: Boolean,
    error: String?,
    unavailable: Boolean,
    onUnlock: () -> Unit,
    onDisable: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnUnlock by rememberUpdatedState(onUnlock)
    var prompted by remember { mutableStateOf(false) }
    // 等 Activity RESUMED 后自动拉起一次系统验证。用一次性标记而不是
    // LaunchedEffect：用户取消后系统弹窗关闭会触发一次 onResume，
    // 若无条件重试会变成「取消 → 又弹」的死循环。
    DisposableEffect(lifecycleOwner) {
        fun promptOnce() {
            if (!prompted) {
                prompted = true
                currentOnUnlock()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) promptOnce()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            promptOnce()
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas),
    ) {
        // 背景触摸拦截层：只挡内容区，不参与按钮所在前景层的点击分发。
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        )
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(QQ3Colors.Surface),
                contentAlignment = Alignment.Center,
            ) {
                QQ3Icon(IconKind.Lock, QQ3Colors.Accent, size = 28.dp)
            }
            Spacer(Modifier.height(QQ3Spacing.md))
            Text(
                "奇瑞 QQ3 已锁定",
                fontSize = QQ3Type.PageTitle,
                fontWeight = FontWeight.SemiBold,
                color = QQ3Colors.Ink,
            )
            Spacer(Modifier.height(QQ3Spacing.sm))
            Text(
                "验证指纹、面容或锁屏密码后继续",
                fontSize = QQ3Type.Value,
                color = QQ3Colors.InkSecondary,
                textAlign = TextAlign.Center,
            )
            if (error != null) {
                Spacer(Modifier.height(QQ3Spacing.md))
                Text(
                    error,
                    fontSize = QQ3Type.Label,
                    color = QQ3Colors.Danger,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(QQ3Spacing.lg))
            QQ3PrimaryButton(
                text = if (busy) "验证中…" else "解锁",
                enabled = !busy,
                onClick = onUnlock,
            )
            if (unavailable) {
                TextButton(onClick = onDisable) {
                    Text(
                        "当前设备没有可用的验证方式，关闭应用锁并进入",
                        fontSize = QQ3Type.Label,
                        color = QQ3Colors.Accent,
                    )
                }
            }
        }
    }
}
