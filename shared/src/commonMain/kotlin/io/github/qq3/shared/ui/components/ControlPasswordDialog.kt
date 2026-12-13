package io.github.qq3.shared.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/**
 * 控制密码输入弹窗：用于**需要控制凭证**的车控（寻车、充电启停）。
 *
 * ## 为什么每次都要输
 *
 * 服务端用控制密码换出一个会过期的远程控制 token，App 不保存密码、也不缓存
 * token——每次操作都是「输密码 → 换 token → 发这一条指令 → 丢弃 token」。
 * token 是 SDK 客户端上的实例级状态，不立刻清掉的话之后**所有**车控都会带着它。
 *
 * ## 这个弹窗同时就是二次确认
 *
 * 需要凭证的动作不再另弹确认框：输入密码这个动作本身比点「确认」更有分量，
 * 而 [warning] 会写明这条指令的实际后果（例如「车辆会鸣笛闪灯」）。
 *
 * ## 密码的安全边界
 *
 * 只存在于本组合的 `remember` 里：不持久化、不进日志、掩码显示，
 * 无论确认还是取消，关闭时立即清空。
 *
 * @param title 弹窗标题，如「寻车」。
 * @param warning 这条指令的后果说明，会原样展示给用户。
 * @param onSubmit 用户确认：参数是输入的控制密码明文，**只应立即用于换 token**。
 */
@Composable
fun ControlPasswordDialog(
    title: String,
    warning: String,
    busy: Boolean,
    onSubmit: (password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }

    fun close() {
        password = ""
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(title) },
        text = {
            Column {
                // 后果说明放在输入框上方：输密码之前先看到「这会让车做什么」
                Text(warning, fontSize = QQ3Type.Label, color = QQ3Colors.InkSecondary)
                Spacer(Modifier.height(QQ3Spacing.md))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(32) },
                    label = { Text("控制密码", fontSize = QQ3Type.Label) },
                    singleLine = true,
                    // 掩码 + 数字键盘：控制密码是数字 PIN
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(QQ3Shapes.Button),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = QQ3Colors.Accent,
                        unfocusedBorderColor = QQ3Colors.Neutral.copy(alpha = 0.4f),
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = QQ3Colors.Accent,
                        focusedLabelColor = QQ3Colors.Accent,
                        unfocusedLabelColor = QQ3Colors.InkSecondary,
                    ),
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val sent = password
                    // 先清空再提交：无论结果如何，密码都不留在输入框里
                    password = ""
                    onSubmit(sent)
                },
                // 空密码不可提交；请求进行中不可重复提交
                enabled = !busy && password.isNotBlank(),
            ) { Text(if (busy) "验证中…" else "确认") }
        },
        dismissButton = {
            TextButton(onClick = { close() }, enabled = !busy) { Text("取消") }
        },
    )
}
