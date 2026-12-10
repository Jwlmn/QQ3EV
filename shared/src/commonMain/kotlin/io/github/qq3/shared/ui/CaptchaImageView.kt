package io.github.qq3.shared.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.CaptchaImage
import io.github.qq3.shared.ui.theme.QQ3Type
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * 验证码图片。
 *
 * 服务端下发的是 data URL，需先剥前缀再解码。解码失败时明确提示，
 * 而不是留空白——否则用户不知道是"图没加载"还是"验证码是空的"。
 */
@Composable
fun CaptchaImageView(
    dataUrl: String?,
    modifier: Modifier = Modifier,
    /** 图未取时的占位文案；null 走原有的「未能解析」错误态 */
    placeholderHint: String? = null,
) {
    val bitmap = remember(dataUrl) {
        CaptchaImage.decode(dataUrl)?.let { bytes ->
            runCatching { bytes.decodeToImageBitmap() }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "图片验证码",
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
            )
        } else if (placeholderHint != null) {
            // 单页登录的预告态：图还没取，先占住位置让用户看到完整流程
            Text(
                placeholderHint,
                fontSize = QQ3Type.Label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "验证码图片未能解析",
                    fontSize = QQ3Type.Value,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    "请点击下方「换一张」重试",
                    fontSize = QQ3Type.Meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
