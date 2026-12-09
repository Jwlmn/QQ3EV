package io.github.qq3.shared

import io.github.cheryvehiclesdk.CheryException
import io.github.cheryvehiclesdk.QQLoginException
import io.github.qq3.shared.ui.authReason
import io.github.qq3.shared.ui.friendlyError
import io.github.qq3.shared.ui.isAuthFailure
import io.github.qq3.shared.ui.looksLikeSessionRejected
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 错误翻译与鉴权判定。
 *
 * 回归背景：账号被顶下线时 SDK 抛 `QQLoginException`，其 `message` 是英文
 * `"QQ login business error"`，界面上曾直接显示这行英文；同时该异常未被
 * 识别为鉴权失败，导致「加载失败 → 自动重试 → 再失败」的无限循环。
 */
class FriendlyErrorTest {

    @Test
    fun qqLoginErrorShowsServerMessageInsteadOfEnglish() {
        val e = QQLoginException("1001", "账号已在其他设备登录")
        assertEquals("账号已在其他设备登录", friendlyError(e))
        assertFalse(
            friendlyError(e).contains("QQ login business error"),
            "不得把 SDK 的英文兜底文案展示给用户",
        )
    }

    @Test
    fun qqLoginErrorWithoutMessageFallsBackToChinese() {
        val text = friendlyError(QQLoginException("1001", ""))
        assertFalse(text.contains("QQ login business error"))
        assertTrue(text.contains("1001"), "应保留业务码便于排查")
    }

    @Test
    fun authReasonCarriesServerMessage() {
        assertEquals("账号已在其他设备登录", authReason(QQLoginException("1001", "账号已在其他设备登录")))
        // 非 QQ 异常没有可用原话，交给固定文案兜底
        assertEquals(null, authReason(CheryException("authentication")))
        assertEquals(null, authReason(QQLoginException("1001", "")))
    }

    @Test
    fun onlyHttp401CountsAsConfirmedCredentialLoss() {
        // 凭据被清 = 用户必须重走图片验证码 + 短信，判据必须很硬
        assertTrue(isAuthFailure(CheryException("authentication")))
    }

    @Test
    fun qqBusinessFailureKeepsCredentials() {
        // 被顶下线走的是 HTTP 200 + code != 0，与「服务端偶发业务错误」
        // 在协议上无法区分，因此不得清凭据，只能提示用户
        assertFalse(isAuthFailure(QQLoginException("1001", "账号已在其他设备登录")))
        // 但界面上应当把「重新登录」当主操作
        assertTrue(looksLikeSessionRejected(QQLoginException("1001", "账号已在其他设备登录")))
        assertFalse(looksLikeSessionRejected(CheryException("authentication")))
        assertFalse(looksLikeSessionRejected(CheryException("timeout")))
    }

    @Test
    fun transientFailuresDoNotClearSession() {
        // 这些情况必须保留登录态，否则一次抖动就把用户踢回登录页
        assertFalse(isAuthFailure(CheryException("timeout")))
        assertFalse(isAuthFailure(CheryException("uncertain")))
        assertFalse(isAuthFailure(CheryException("http", "503")))
        assertFalse(isAuthFailure(CheryException("protocol")))
        assertFalse(isAuthFailure(java.net.SocketTimeoutException()))
    }

    @Test
    fun existingTranslationsStillWork() {
        assertTrue(friendlyError(CheryException("timeout")).contains("超时"))
        assertTrue(friendlyError(CheryException("authentication")).contains("重新登录"))
        assertTrue(friendlyError(IllegalArgumentException("Failed requirement.")).contains("手机号"))
    }
}
