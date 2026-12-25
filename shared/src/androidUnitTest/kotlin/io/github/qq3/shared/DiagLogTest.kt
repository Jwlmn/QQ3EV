package io.github.qq3.shared

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 诊断日志：脱敏、清理、导出表头与容量上限。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagLogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val logFile: File
        get() = File(context.filesDir, "logs/qq3-log.txt")

    @BeforeTest
    fun setup() {
        DiagLog.init(context)
        DiagLog.clear()
    }

    @Test
    fun writesAndSanitizesSensitiveValues() {
        DiagLog.info("Test", "VIN=LSVAA4187E2123456 phone=13812345678 token=abc123")

        val text = logFile.readText()
        assertTrue(text.contains("[VIN]"))
        assertTrue(text.contains("[手机号]"))
        assertTrue(text.contains("token=[已脱敏]"))
        assertFalse(text.contains("LSVAA4187E2123456"))
        assertFalse(text.contains("13812345678"))
        assertFalse(text.contains("abc123"))
    }

    @Test
    fun clearRemovesLogAndSummary() {
        DiagLog.info("Test", "hello")
        assertTrue(DiagLog.summary() != "暂无日志")

        assertTrue(DiagLog.clear())

        assertFalse(logFile.exists())
        assertEquals("暂无日志", DiagLog.summary())
        assertNull(DiagLog.exportFile(listOf("HEADER")))
    }

    @Test
    fun exportPrependsHeader() {
        DiagLog.info("Test", "hello")
        val file = assertNotNull(DiagLog.exportFile(listOf("HEADER")))
        val text = file.readText()
        assertTrue(text.startsWith("HEADER\n"))
        assertTrue(text.contains("---- 日志开始 ----"))
        assertTrue(text.contains("hello"))
    }

    @Test
    fun trimsWhenExceedingCap() {
        val filler = "x".repeat(900)
        repeat(1300) { i -> DiagLog.info("Bulk", "$i $filler") }

        assertTrue(logFile.length() <= 1024 * 1024 + 2000)
        val text = logFile.readText()
        assertTrue(text.contains("1299"))
    }
}
