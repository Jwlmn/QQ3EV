package io.github.cheryvehiclesdk

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom

class Config(val values: JSONObject) {
    fun get(key: String): String = values.getString(key)
    companion object {
        /**
         * 从 classpath 读取内置的协议 JSON（不打进 Android assets，
         * 便于单元测试直接引用同一份配置）。
         */
        fun bundled(): Config {
            fun read(name: String): String = Config::class.java.getResourceAsStream("/$name")
                ?.bufferedReader()?.use { it.readText() }
                ?: throw CheryException("config", name)
            return Config(
                JSONObject(read("protocol_defaults.json"))
                    .put("stsp", JSONObject(read("stsp_defaults.json")))
            )
        }
        fun fromJson(text: String): Config = Config(JSONObject(text))
    }
}
/** Contains credentials. Never log or store without platform secure storage. */
class Session(var phone: String = "", var deviceId: String = UUID.randomUUID().toString(), var app: JSONObject = JSONObject(), var sdk: JSONObject = JSONObject()) {
    fun toJson(): String = JSONObject().put("version",1).put("phone",phone).put("device_id",deviceId).put("app",filtered(app,listOf("accessToken","refreshToken","expireAt","refreshExpireAt"))).put("sdk",filtered(sdk,listOf("sdk_token","sdk_token_expire","sdk_refresh_token","sdk_refresh_token_expire","userId","dtspUserId","stspUserId","appSecret"))).toString()
    private fun filtered(value: JSONObject,fields: List<String>): JSONObject { val out=JSONObject(); fields.forEach { if(value.has(it) && !value.isNull(it)) out.put(it,value.get(it)) }; return out }
    override fun toString(): String = "Session(<redacted>)"
    companion object {
        fun fromJson(text: String): Session { val v=JSONObject(text); return Session(v.optString("phone"),v.optString("device_id",UUID.randomUUID().toString()),v.optJSONObject("app") ?: JSONObject(),v.optJSONObject("sdk") ?: JSONObject()) }
    }
}
data class CommandTicket(val vin: String, val seq: String, val action: String, val accepted: Boolean = true, val platform: Int = 0)
data class CommandResult(val status: String, val result: String = "", val reasons: JSONArray = JSONArray(), val message: String = "", val resultTime: String = "") {
    val resultCode: String get() = result
    companion object {
        /**
         * 从失败回执的 reason 数组里提取人类可读的原因。
         *
         * 服务端元素形如 `{"code":"95","errMsg":"车辆已启动，无法执行"}`；
         * 字段名跨车型不统一，逐个尝试常见键。优先返回**第一条带文本**的
         * 条目——服务端可能同时给出多条 reason（如 `{"code":"1"}` 无内文 +
         * `{"code":"95","errMsg":"车辆已启动"}`），有内文的比裸码更有价值；
         * 全部条目都没有内文时才回退为第一条的 code。
         * 不猜测码表语义：码到文案的映射由调用方决定。
         */
        internal fun extractReason(reasons: JSONArray): String {
            var firstCode = ""
            for (i in 0 until reasons.length()) {
                val item = reasons.opt(i)
                if (item is String && item.isNotBlank()) return item
                if (item !is JSONObject) continue
                for (key in listOf("errMsg", "msg", "message", "reason", "description")) {
                    val text = item.optString(key).takeIf { it.isNotBlank() } ?: continue
                    return text
                }
                // 记住第一条的 code，但继续找后面可能有内文的条目
                if (firstCode.isEmpty()) {
                    firstCode = item.optString("code").takeIf { it.isNotBlank() } ?: ""
                }
            }
            return firstCode
        }

        fun parse(body: Any?, ticket: CommandTicket): CommandResult {
            val content=(body as? JSONObject)?.optJSONObject("content") ?: return CommandResult("pending")
            val data=content.optJSONObject("data") ?: return CommandResult("pending")
            if(content.optString("serviceType")=="5A02" || data.optString("seq")!=ticket.seq || (content.optString("vin").isNotEmpty() && content.optString("vin")!=ticket.vin)) return CommandResult("pending")
            val result=data.optString("result")
            if(result in listOf("1","3","4","6")) { val reasons=data.optJSONArray("reason") ?: JSONArray(); return CommandResult("failed",result,reasons,extractReason(reasons)) }
            if(result=="5" || (result=="2" && data.optString("hasAsy")!="1")) return CommandResult("success",result)
            return CommandResult(if(result=="2") "intermediate" else "pending",result)
        }
    }
}
/** Messages intentionally exclude server payloads and credentials. */
class CheryException(val kind: String, val code: String = "", val ticket: CommandTicket? = null): Exception("Chery SDK: $kind${if(code.isEmpty()) "" else " ($code)"}")

/**
 * NTSP 控制密码接口的返回。
 *
 * [token] 是用来放进 `x-Rc-Pwd` 的远程控制 token，**不是控制密码**。
 * 调用方只在内存中持有，不要写盘、导出或记日志。
 *
 * [expiresInMs] 是服务端给出的可复用时长（毫秒）。0 表示服务端未给出可信的有效期，
 * 此时 token 只应供**下一次**控制请求使用一次——不假定为 30 分钟。
 */
data class NtspPasswordVerification(val token: String, val expiresInMs: Long)

/**
 * 控制密码接口被拒时服务端的原始回答。
 *
 * 只作为 [CheryException] 的 cause 附加，不进入异常消息本身：
 * `CheryException` 的约定是消息不含服务端载荷，这样既不破坏该约定，
 * 排查时又能拿到原话来区分「密码错误」与「channelCode 不对」。
 */
class NtspPasswordReject(val code: String, val serverMessage: String): Exception("NTSP password rejected ($code)")

object ProtocolCrypto {
    private val random=SecureRandom()
    fun aes(text: String, key: ByteArray, iv: ByteArray): ByteArray {
        require(key.size in listOf(16,24,32) && iv.size==16)
        val cipher=Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES"),IvParameterSpec(iv))
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    }
    fun appEncrypt(text: String, key: ByteArray, iv: ByteArray = ByteArray(16).also { random.nextBytes(it) }): String = Base64.getEncoder().encodeToString(iv+aes(text,key,iv)).replace('+','-')
    fun password(text: String, random: String, iv: String): String = Base64.getEncoder().encodeToString(aes("$text|$random",random.toByteArray(Charsets.UTF_8),iv.toByteArray(Charsets.UTF_8)))
    private fun scalar(v: Any?): String = when(v) { null,JSONObject.NULL -> "null"; is String -> v; else -> JSONArray().put(v).toString().let { it.substring(1,it.length-1) } }
    fun canonical(body: JSONObject): String = body.keys().asSequence().sorted().joinToString("") { key ->
        val v=body.get(key)
        val value=when(v) {
            is JSONObject -> canonical(v)
            is JSONArray -> { var out="";for(i in 0 until v.length()) { when(val item=v.get(i)) { is JSONObject -> { out+=canonical(item);out=out.removeSuffix("&") };is JSONArray -> throw IllegalArgumentException("Nested arrays are unsupported");else -> out+=scalar(item) } };out }
            else -> scalar(v)
        }
        "$key=$value&"
    }
    fun sign(body: JSONObject, secret: String, nonce: String, timestamp: String, brand: String="chery"): String {
        val mac=Mac.getInstance("HmacSHA256"); mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8),"HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal((canonical(body)+"secretKey=$secret&nonce=$nonce&timestamp=$timestamp&x-App-Id=$brand").toByteArray(Charsets.UTF_8))).uppercase(java.util.Locale.ROOT)
    }
}
