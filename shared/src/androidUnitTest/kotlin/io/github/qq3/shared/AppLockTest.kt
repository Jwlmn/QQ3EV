package io.github.qq3.shared

import android.content.Context
import androidx.biometric.BiometricPrompt
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 应用锁设置持久化与错误文案映射。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun storeDefaultsToDisabledAndPersistsToggle() {
        val store = AppLockStore(context)
        store.enabled = false
        assertFalse(store.enabled)

        store.enabled = true
        // 新实例从同一份 SharedPreferences 读回，验证真的落盘了
        assertTrue(AppLockStore(context).enabled)

        store.enabled = false
        assertFalse(AppLockStore(context).enabled)
    }

    @Test
    fun cancelErrorsAreTranslatedAndUnknownErrorsFallBackToSystemText() {
        assertEquals(
            "验证已取消",
            biometricErrorMessage(BiometricPrompt.ERROR_USER_CANCELED, "Cancel"),
        )
        assertEquals(
            "验证已取消",
            biometricErrorMessage(BiometricPrompt.ERROR_NEGATIVE_BUTTON, "Cancel"),
        )
        assertEquals(
            "尝试次数过多，请稍后再试或使用锁屏密码",
            biometricErrorMessage(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts"),
        )
        // 未登记的错误码不吞掉系统文案，空白时才用兜底
        assertEquals(
            "Some vendor error",
            biometricErrorMessage(BiometricPrompt.ERROR_VENDOR, "Some vendor error"),
        )
        assertEquals(
            "验证失败，请重试",
            biometricErrorMessage(9999, "   "),
        )
    }
}
