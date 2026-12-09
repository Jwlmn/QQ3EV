package io.github.cheryvehiclesdk

import org.json.JSONObject
import java.io.File
import java.net.URL
import org.junit.Test
import org.junit.Assert.*

/**
 * 账号被顶下线的 SDK 侧语义。
 *
 * 回归背景：QQ 通道被顶时不返回 HTTP 401，而是 HTTP 200 + 业务码 `code != 0`。
 * 若上层只按 `CheryException("authentication")` 判断鉴权失败，就会漏掉这条
 * 最常见的路径——表现为 App 一直重试、界面频闪。这里锁定两点：
 *
 * 1. 业务失败必须抛 [QQLoginException]，并带上服务端 `code` / `msg`；
 * 2. 失败不得改动既有会话（不能因为一次被顶就把本地凭据清空）。
 */
class QQKickedSessionTest {

    private val phone = "00000000000"

    private class Fake(private val replies: MutableList<HTTPResponse>) : HTTPTransport {
        val paths = mutableListOf<String>()
        override fun request(
            method: String,
            url: String,
            headers: Map<String, String>,
            body: String?,
            timeoutMillis: Int,
        ): HTTPResponse {
            paths.add(URL(url).path)
            if (replies.isEmpty()) throw CheryException("transport")
            return replies.removeAt(0)
        }
    }

    private fun client(h: Fake): CheryClient {
        val c = CheryClient(Config.fromJson(File("src/main/assets/protocol_defaults.json").readText()), h)
        c.importSession(
            Session(
                phone,
                "synthetic-device",
                JSONObject().put("accessToken", "stale-app-token"),
                JSONObject().put("sdk_token", "stale-sdk").put("userId", "old-user"),
            )
        )
        return c
    }

    @Test
    fun kickedAccountRaisesQQLoginExceptionWithServerReason() {
        val h = Fake(mutableListOf(HTTPResponse(200, """{"code":"1001","msg":"账号已在其他设备登录"}""")))
        val c = client(h)
        val e = assertThrows(QQLoginException::class.java) { c.qqVehicles() }
        assertEquals("1001", e.code)
        assertEquals("账号已在其他设备登录", e.serverMessage)
        // SDK 兜底文案是英文，上层必须改读 serverMessage
        assertEquals("QQ login business error", e.message)
        assertEquals(1, h.paths.size)
        assertEquals("/iapp/appUserCar/v2/myCarList", h.paths[0])
    }

    @Test
    fun kickedAccountDoesNotWipeStoredSession() {
        val h = Fake(mutableListOf(HTTPResponse(200, """{"code":"1001","msg":"账号已在其他设备登录"}""")))
        val c = client(h)
        val before = c.exportSession().toJson()
        assertThrows(QQLoginException::class.java) { c.qqVehicles() }
        // 是否清会话由上层决定，SDK 不得擅自改动
        assertEquals(before, c.exportSession().toJson())
    }

    @Test
    fun repeatedKickedCallsKeepFailingInsteadOfSucceeding() {
        // 被顶后服务端不会自愈：每次调用都应稳定失败，
        // 这样上层才有机会识别为终态并停止重试。
        val h = Fake(
            mutableListOf(
                HTTPResponse(200, """{"code":"1001","msg":"账号已在其他设备登录"}"""),
                HTTPResponse(200, """{"code":"1001","msg":"账号已在其他设备登录"}"""),
            )
        )
        val c = client(h)
        repeat(2) {
            assertThrows(QQLoginException::class.java) { c.qqVehicles() }
        }
        assertEquals(2, h.paths.size)
    }

    @Test
    fun transportFailureIsNotMisreadAsAuthFailure() {
        // 断网必须保留登录态，否则一次网络抖动就把用户踢回登录页
        val h = Fake(mutableListOf())
        val c = client(h)
        val e = assertThrows(CheryException::class.java) { c.qqVehicles() }
        assertEquals("transport", e.kind)
        assertNotEquals("authentication", e.kind)
    }

    @Test
    fun httpUnauthorizedStillReportsAuthentication() {
        val h = Fake(mutableListOf(HTTPResponse(401, "")))
        val c = client(h)
        val e = assertThrows(CheryException::class.java) { c.qqVehicles() }
        assertEquals("authentication", e.kind)
    }
}
