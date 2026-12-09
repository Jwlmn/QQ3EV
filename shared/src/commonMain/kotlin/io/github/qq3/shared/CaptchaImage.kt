package io.github.qq3.shared

/**
 * 验证码图片解码。
 *
 * 服务端返回的是 **data URL**（`data:image/png;base64,iVBOR...`），
 * 不是纯 base64——直接解码会抛 `Incorrect padding`。这里统一处理：
 * 1. 剥掉 `data:...;base64,` 前缀
 * 2. 移除所有空白字符
 * 3. 补齐 base64 padding
 */
object CaptchaImage {

    private val BASE64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    /** 把 data URL 或裸 base64 转成字节数组；非法输入返回 null 而非抛异常。 */
    fun decode(raw: String?): ByteArray? {
        if (raw.isNullOrBlank()) return null

        var body = raw
        val comma = body.indexOf(',')
        if (body.startsWith("data:") && comma > 0) {
            body = body.substring(comma + 1)
        }
        // 去空白（含换行）
        body = body.filterNot { it.isWhitespace() }
        if (body.isEmpty()) return null

        // 补齐 padding 到 4 的倍数
        val remainder = body.length % 4
        if (remainder != 0) {
            body += "=".repeat(4 - remainder)
        }
        return base64Decode(body)
    }

    /** 纯 Kotlin base64 解码，避免依赖平台 API。 */
    private fun base64Decode(input: String): ByteArray? {
        val out = ArrayList<Byte>(input.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (c in input) {
            if (c == '=') break
            val v = BASE64_ALPHABET.indexOf(c)
            if (v < 0) return null // 含非法字符
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
