package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertNotNull
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 端到端渲染验证：data URL → 字节 → ImageBitmap。
 *
 * 使用 /tmp/cap_raw.txt 中的真实服务端返回（若存在），
 * 验证 Compose 能真正解码出图片，而不只是字节数组正确。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
// 用真实 Skia 图形栈解码，否则 BitmapFactory 是空实现
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptchaRenderTest {

    @Test
    fun realDataUrlDecodesToBitmap() {
        val f = java.io.File("/tmp/cap_raw.txt")
        if (!f.exists()) return // CI 无真实样本时跳过

        val raw = f.readText().trim()
        val bytes = CaptchaImage.decode(raw)
        assertNotNull(bytes, "data URL 应能解码为字节")

        val bmp = bytes.decodeToImageBitmap()
        assertNotNull(bmp)
        println("真实验证码图片尺寸: ${bmp.width}x${bmp.height}")
        kotlin.test.assertTrue(bmp.width > 0 && bmp.height > 0)
    }

    @Test
    fun syntheticPngDecodes() {
        val b64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val bytes = CaptchaImage.decode("data:image/png;base64,$b64")
        assertNotNull(bytes)
        val bmp = bytes.decodeToImageBitmap()
        assertNotNull(bmp)
        println("合成 PNG 尺寸: ${bmp.width}x${bmp.height}")
    }
}
