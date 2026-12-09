package io.github.cheryvehiclesdk

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*

/**
 * NTSP 回执失败原因提取。
 *
 * 背景：空调远控失败时，服务端在 `reason` 数组里带有失败内文
 * （如 `{"code":"95","errMsg":"车辆已启动，无法执行"}`），但
 * `CommandResult.parse` 原先只保留数组不提取文字，上层只能显示
 * 裸码（"执行失败（码 95）"），用户无法区分"车辆已启动"和
 * "无权限"。这里锁定提取行为。
 */
class CommandResultReasonTest {

    private val vin = "LAAAAAAAAAAAAAAAA"

    /** reason 参数支持传对象（解析其 JSON）或带引号的字符串字面量 */
    private fun failedBody(result: String, reason: String): JSONObject =
        JSONObject().put(
            "content",
            JSONObject().put(
                "data",
                JSONObject()
                    .put("seq", "seq-1")
                    .put("result", result)
                    .put("reason", JSONArray().put(JSONObject(reason))),
            ),
        )

    @Test
    fun extractsErrMsgFromReasonObject() {
        val body = failedBody(
            "6",
            JSONObject().put("code", "95").put("errMsg", "车辆已启动，无法执行").toString(),
        )
        val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
        assertEquals("failed", r.status)
        assertEquals("6", r.result)  // 回执结果码：6=车辆拒绝
        assertEquals("车辆已启动，无法执行", r.message)
    }

    @Test
    fun fallsBackToMsgAndMessageKeys() {
        for (key in listOf("msg", "message")) {
            val item = JSONObject().put("code", "31").put(key, "车辆已启动，无法执行")
            val body = failedBody("6", item.toString())
            val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
            // JUnit4 的三参数签名是 assertEquals(message, expected, actual)——message 在前
            assertEquals("键 $key 应被识别", "车辆已启动，无法执行", r.message)
        }
    }

    @Test
    fun plainStringReasonIsUsedDirectly() {
        // reason 元素直接是字符串的情形
        val body = JSONObject().put(
            "content",
            JSONObject().put(
                "data",
                JSONObject()
                    .put("seq", "seq-1")
                    .put("result", "6")
                    .put("reason", JSONArray().put("车辆已启动，无法执行")),
            ),
        )
        val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
        assertEquals("车辆已启动，无法执行", r.message)
    }

    @Test
    fun missingTextFallsBackToCode() {
        val item = JSONObject().put("code", "95")
        val body = failedBody("6", item.toString())
        val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
        assertEquals("95", r.message)
    }

    @Test
    fun emptyReasonLeavesMessageBlank() {
        val body = failedBody("6", JSONObject().toString())
        val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
        assertEquals("", r.message)
    }

    @Test
    fun firstReasonWithTextWins() {
        val reasons = JSONArray()
            .put(JSONObject().put("code", "1"))
            .put(JSONObject().put("code", "95").put("errMsg", "车辆已启动，无法执行"))
        val body = JSONObject().put(
            "content",
            JSONObject().put(
                "data",
                JSONObject().put("seq", "seq-1").put("result", "6").put("reason", reasons),
            ),
        )
        val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
        assertEquals("车辆已启动，无法执行", r.message)
    }

    @Test
    fun successResultKeepsBlankMessage() {
        val body = JSONObject().put(
            "content",
            JSONObject().put(
                "data",
                JSONObject().put("seq", "seq-1").put("result", "5"),
            ),
        )
        val r = CommandResult.parse(body, CommandTicket(vin, "seq-1", "air_on"))
        assertEquals("success", r.status)
        assertEquals("", r.message)
    }
}
