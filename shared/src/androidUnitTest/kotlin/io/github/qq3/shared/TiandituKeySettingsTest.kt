package io.github.qq3.shared

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 天地图密钥持久化：两个 Key 独立保存、去首尾空格、可清除。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TiandituKeySettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun defaultsBlankAndPersistsBothKeys() {
        val store = TiandituKeySettings(context)
        store.clear()
        assertEquals("", store.webKey)
        assertEquals("", store.androidKey)

        store.save(" web-key ", " android-key ")
        // 新实例从同一份 SharedPreferences 读回，验证真的落盘了
        val reloaded = TiandituKeySettings(context)
        assertEquals("web-key", reloaded.webKey)
        assertEquals("android-key", reloaded.androidKey)

        reloaded.clear()
        assertTrue(TiandituKeySettings(context).webKey.isEmpty())
        assertTrue(TiandituKeySettings(context).androidKey.isEmpty())
    }
}
