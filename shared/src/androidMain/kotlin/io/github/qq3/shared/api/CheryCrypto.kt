package io.github.qq3.shared.api

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object ProtocolCrypto {
    private val random = SecureRandom()

    fun aes(text: String, key: ByteArray, iv: ByteArray): ByteArray {
        require(key.size in listOf(16, 24, 32) && iv.size == 16)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    fun appEncrypt(
        text: String,
        key: ByteArray,
        iv: ByteArray = ByteArray(16).also { random.nextBytes(it) },
    ): String = Base64.getEncoder().encodeToString(iv + aes(text, key, iv)).replace('+', '-')

    private fun scalar(v: Any?): String = when (v) {
        null, JSONObject.NULL -> "null"
        is String -> v
        else -> JSONArray().put(v).toString().let { it.substring(1, it.length - 1) }
    }

    fun canonical(body: JSONObject): String = body.keys().asSequence().sorted().joinToString("") { key ->
        val v = body.get(key)
        val value = when (v) {
            is JSONObject -> canonical(v)
            is JSONArray -> {
                var out = ""
                for (i in 0 until v.length()) {
                    when (val item = v.get(i)) {
                        is JSONObject -> {
                            out += canonical(item)
                            out = out.removeSuffix("&")
                        }
                        is JSONArray -> throw IllegalArgumentException("Nested arrays are unsupported")
                        else -> out += scalar(item)
                    }
                }
                out
            }
            else -> scalar(v)
        }
        "$key=$value&"
    }

    fun sign(
        body: JSONObject,
        secret: String,
        nonce: String,
        timestamp: String,
        brand: String = "chery",
    ): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val payload = canonical(body) + "secretKey=$secret&nonce=$nonce&timestamp=$timestamp&x-App-Id=$brand"
        return Base64.getEncoder().encodeToString(mac.doFinal(payload.toByteArray(Charsets.UTF_8)))
            .uppercase(java.util.Locale.ROOT)
    }
}

/** 服务端业务码与说明；默认错误字符串不包含凭据。 */
internal class QQLoginException(val code: String, val serverMessage: String) :
    Exception("QQ login business error")

internal object QQLoginProtocol {
    const val BASE = "https://qq-app.mychery.com"
    const val IMAGE_PATH = "/iapp/user/generateValidateCode"
    const val SMS_PATH = "/iapp/user/sms/send/withImage"
    const val LOGIN_PATH = "/iapp/user/loginWithBody2"
    private val key = Base64.getDecoder().decode("nikj4liDc4IWcEpxphgq6A==")
    private val iv = Base64.getDecoder().decode("vnSIJRf1/meurpKBZZcddA==")
    private const val signingKey = "2ae4aaf29c920987e3b8a82a635e3cf96b4bf9115fd510fc8439735d66a5ed40"

    fun hasControl(value: String): Boolean = value.any { it.code < 32 || it.code == 127 }

    fun encrypt(value: String): String =
        if (value.isEmpty()) value else Base64.getEncoder().encodeToString(ProtocolCrypto.aes(value, key, iv))

    private fun phone(value: String) {
        require(Regex("[0-9]{11}").matches(value))
    }

    fun imageBody(phone: String): JSONObject {
        phone(phone)
        return JSONObject().put("phone", encrypt(phone)).put("smsType", 3)
    }

    fun smsBody(phone: String, imageCode: String): JSONObject {
        phone(phone)
        require(imageCode.isNotBlank() && imageCode.length <= 32 && !hasControl(imageCode))
        return JSONObject().put("phone", encrypt(phone)).put("type", 3).put("imageCode", imageCode)
    }

    fun loginBody(phone: String, code: String): JSONObject {
        phone(phone)
        require(Regex("[0-9]{4,8}").matches(code))
        return JSONObject().put("account", encrypt(phone)).put("code", encrypt(code)).put("loginType", "1")
    }

    fun headers(
        path: String,
        body: JSONObject,
        deviceId: String,
        timestamp: String = System.currentTimeMillis().toString(),
        nonce: String = UUID.randomUUID().toString().replace("-", "").take(10),
    ): Map<String, String> {
        require(deviceId.isNotEmpty() && !hasControl(deviceId))
        val params = body.keys().asSequence().associateWith { key ->
            val value = body.get(key)
            require(value is String || value is Number || value is Boolean)
            value.toString()
        }.toMutableMap()
        params["device-id"] = deviceId
        params["timestamp"] = timestamp
        params["nonce"] = nonce
        val canonical = params.keys.sorted().joinToString("&") { "$it=${params.getValue(it)}" } + "&key=" + signingKey
        val sign = MessageDigest.getInstance("MD5").digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it.toInt() and 255) }
        return mapOf(
            "device-id" to deviceId,
            "timestamp" to timestamp,
            "nonce" to nonce,
            "sign" to sign,
            "url" to path,
            "app-brand" to "QQ",
            "TENANT-ID" to "100001",
            "platform" to "7",
            "app-v" to "1.0.11",
            "firstRegisterPlatform" to "APP",
            "Accept-Language" to "zh_CN",
            "channel" to "",
            "dev-model" to "CheryVehicleSDK",
            "brand" to "generic",
            "manufacturer" to "generic",
            "Time-Zone" to "Asia/Shanghai",
            "tlogTraceId" to UUID.randomUUID().toString().replace("-", ""),
            "Content-Type" to "application/json",
        )
    }
}
