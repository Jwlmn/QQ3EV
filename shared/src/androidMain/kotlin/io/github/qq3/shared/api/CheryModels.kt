package io.github.qq3.shared.api

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** QQ3 远程接口的内置配置。 */
internal class Config(val values: JSONObject) {
    fun get(key: String): String = values.getString(key)

    companion object {
        fun fromJson(text: String): Config = Config(JSONObject(text))

        fun bundled(): Config = Config(
            JSONObject()
                .put("app_version", "3.7.4")
                .put("app_version_code", "26052101")
                .put("bff_base", "https://mobile-consumer-sapp.chery.cn")
                .put("ntsp_base", "https://app-lioncloud.mychery.com")
                .put("brand", "chery")
                .put("app_body_key_base64", "vVfnp9ozfDQyonMKuqgZUWjtdV+7PtBqtMCwJqz2HKQ=")
                .put("ntsp_app_secret", "de07173a4e4b35c3067fb5333e48e300")
        )
    }
}

/** 会话凭据。不要在没有平台安全存储的情况下记录或存储它。 */
internal class Session(
    var phone: String = "",
    var deviceId: String = UUID.randomUUID().toString(),
    var app: JSONObject = JSONObject(),
    var sdk: JSONObject = JSONObject(),
) {
    fun toJson(): String = JSONObject()
        .put("version", 1)
        .put("phone", phone)
        .put("device_id", deviceId)
        .put("app", filtered(app, listOf("accessToken", "expireAt")))
        .put("sdk", filtered(sdk, listOf("sdk_token", "sdk_token_expire", "userId")))
        .toString()

    private fun filtered(value: JSONObject, fields: List<String>): JSONObject {
        val out = JSONObject()
        fields.forEach { if (value.has(it) && !value.isNull(it)) out.put(it, value.get(it)) }
        return out
    }

    override fun toString(): String = "Session(<redacted>)"

    companion object {
        fun fromJson(text: String): Session {
            val v = JSONObject(text)
            return Session(
                v.optString("phone"),
                v.optString("device_id", UUID.randomUUID().toString()),
                v.optJSONObject("app") ?: JSONObject(),
                v.optJSONObject("sdk") ?: JSONObject(),
            )
        }
    }
}

internal data class CommandTicket(
    val vin: String,
    val seq: String,
    val action: String,
    val accepted: Boolean = true,
)

internal data class CommandResult(
    val status: String,
    val result: String = "",
    val reasons: JSONArray = JSONArray(),
    val message: String = "",
) {
    companion object {
        /**
         * 从失败回执的 reason 数组里提取人类可读的原因。
         *
         * 服务端元素形如 `{"code":"95","errMsg":"车辆已启动，无法执行"}`；
         * 优先返回第一条带文本的条目，全部没有内文时才回退为第一条的 code。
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
                if (firstCode.isEmpty()) {
                    firstCode = item.optString("code").takeIf { it.isNotBlank() } ?: ""
                }
            }
            return firstCode
        }

        fun parse(body: Any?, ticket: CommandTicket): CommandResult {
            val content = (body as? JSONObject)?.optJSONObject("content") ?: return CommandResult("pending")
            val data = content.optJSONObject("data") ?: return CommandResult("pending")
            if (content.optString("serviceType") == "5A02" ||
                data.optString("seq") != ticket.seq ||
                (content.optString("vin").isNotEmpty() && content.optString("vin") != ticket.vin)
            ) return CommandResult("pending")
            val result = data.optString("result")
            if (result in listOf("1", "3", "4", "6")) {
                val reasons = data.optJSONArray("reason") ?: JSONArray()
                return CommandResult("failed", result, reasons, extractReason(reasons))
            }
            if (result == "5" || (result == "2" && data.optString("hasAsy") != "1")) {
                return CommandResult("success", result)
            }
            return CommandResult(if (result == "2") "intermediate" else "pending", result)
        }
    }
}

/** 异常消息刻意不包含服务端载荷与凭据。 */
internal class CheryException(
    val kind: String,
    val code: String = "",
    val ticket: CommandTicket? = null,
) : Exception("Chery SDK: $kind${if (code.isEmpty()) "" else " ($code)"}")

/** NTSP 控制密码接口的返回。token 不是控制密码，只在内存中持有。 */
internal data class NtspPasswordVerification(val token: String, val expiresInMs: Long)

/** 控制密码接口被拒时服务端的原始回答，仅作为 [CheryException] 的 cause 附加。 */
internal class NtspPasswordReject(val code: String, val serverMessage: String) :
    Exception("NTSP password rejected ($code)")
