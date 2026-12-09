package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 验证码解码测试。
 *
 * 关键回归点：服务端返回的是 **data URL**，早期直接 base64 解码会抛
 * `binascii.Error: Incorrect padding`（Python 端已实测踩过）。
 */
class CaptchaImageTest {

    // 1x1 PNG 的 base64（无 padding 问题的最小样本）
    private val pngB64 =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="

    @Test
    fun decodesDataUrl() {
        val bytes = CaptchaImage.decode("data:image/png;base64,$pngB64")
        assertNotNull(bytes)
        // PNG 魔数 89 50 4E 47
        assertEquals(0x89.toByte(), bytes[0])
        assertEquals('P'.code.toByte(), bytes[1])
        assertEquals('N'.code.toByte(), bytes[2])
        assertEquals('G'.code.toByte(), bytes[3])
    }

    @Test
    fun decodesBareBase64() {
        assertNotNull(CaptchaImage.decode(pngB64))
    }

    @Test
    fun handlesMissingPadding() {
        // 去掉末尾 '==' 模拟服务端返回 padding 不足
        val noPad = pngB64.trimEnd('=')
        val bytes = CaptchaImage.decode(noPad)
        assertNotNull(bytes)
        assertEquals(0x89.toByte(), bytes[0])
    }

    @Test
    fun stripsWhitespace() {
        val withBreaks = "data:image/png;base64," + pngB64.chunked(40).joinToString("\n")
        assertNotNull(CaptchaImage.decode(withBreaks))
    }

    @Test
    fun rejectsInvalidInput() {
        assertNull(CaptchaImage.decode(null))
        assertNull(CaptchaImage.decode(""))
        assertNull(CaptchaImage.decode("   "))
        // 非法字符
        assertNull(CaptchaImage.decode("data:image/png;base64,!!!not-base64!!!"))
    }

    @Test
    fun decodedLengthIsSane() {
        val bytes = CaptchaImage.decode("data:image/png;base64,$pngB64")
        assertNotNull(bytes)
        assertTrue(bytes.size > 50, "PNG 解码后应有合理字节数，实际 ${bytes.size}")
    }
}
