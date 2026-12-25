package io.github.qq3.shared

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本机诊断日志：供「我的 → 诊断日志」清理 / 导出，排查偶发问题时按
 * 「先清除 → 复现 → 导出」的流程使用。
 *
 * 约定：
 * - 只写关键事件（网络元信息、车控下发/回执、手环桥接、异常类别），
 *   **不写** token、Cookie、VIN、手机号、验证码、坐标、控制密码、请求/响应原文；
 * - [append] 内再做一次兜底脱敏，防止调用方误传；
 * - 单文件上限 [MAX_BYTES]，超限时丢弃前半段，只保留最新日志；
 * - 写入失败静默忽略，日志问题不能影响车控与页面。
 */
object DiagLog {
    private const val MAX_BYTES = 1024 * 1024
    private const val MAX_LINE_CHARS = 1000
    private const val DIR_NAME = "logs"
    private const val FILE_NAME = "qq3-log.txt"
    private const val EXPORT_NAME = "qq3-log-export.txt"

    private val lock = Any()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val shortTimeFormat = SimpleDateFormat("HH:mm", Locale.US)

    /** 兜底脱敏：VIN、手机号、常见凭据键值。 */
    private val vinRegex = Regex("(?<![A-Z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Z0-9])")
    private val phoneRegex = Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)")
    private val secretRegex = Regex(
        "(?i)(access_token|token|password|authorization|x-rc-pwd|密码)\\s*[=:：]\\s*\\S+",
    )

    @Volatile
    private var logDir: File? = null

    /** 应用启动时调用一次；未初始化时所有写入为空操作。 */
    fun init(context: Context) {
        synchronized(lock) {
            val dir = File(context.applicationContext.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            logDir = dir
        }
    }

    fun info(tag: String, message: String) = append('I', tag, message, null)

    fun warn(tag: String, message: String) = append('W', tag, message, null)

    fun error(tag: String, message: String, throwable: Throwable? = null) =
        append('E', tag, message, throwable)

    private fun append(level: Char, tag: String, message: String, throwable: Throwable?) {
        val dir = logDir ?: return
        val raw = buildString {
            append(message)
            if (throwable != null) {
                append(" (").append(throwable.javaClass.simpleName)
                throwable.message?.let { append(": ").append(it) }
                append(")")
            }
        }
        val clean = sanitize(raw)
        synchronized(lock) {
            try {
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, FILE_NAME)
                trimIfNeeded(file)
                val line = "${timeFormat.format(Date())} $level/$tag: $clean\n"
                file.appendText(line, Charsets.UTF_8)
            } catch (_: Exception) {
                // 日志失败不能影响业务
            }
        }
    }

    private fun sanitize(value: String): String {
        var s = value.replace('\r', ' ').replace('\n', ' ')
        s = secretRegex.replace(s) { "${it.groupValues[1]}=[已脱敏]" }
        s = vinRegex.replace(s, "[VIN]")
        s = phoneRegex.replace(s, "[手机号]")
        if (s.length > MAX_LINE_CHARS) s = s.take(MAX_LINE_CHARS) + "…"
        return s
    }

    /** 超过上限时保留最后约一半，按行边界截断。 */
    private fun trimIfNeeded(file: File) {
        if (!file.exists() || file.length() <= MAX_BYTES) return
        val bytes = file.readBytes()
        val keep = MAX_BYTES / 2
        var start = bytes.size - keep
        while (start < bytes.size && bytes[start] != '\n'.code.toByte()) start++
        if (start < bytes.size) start++
        file.writeBytes(bytes.copyOfRange(start, bytes.size))
    }

    /** 清除全部诊断日志与上次导出的临时文件。 */
    fun clear(): Boolean {
        synchronized(lock) {
            val dir = logDir ?: return false
            val a = File(dir, FILE_NAME).let { !it.exists() || it.delete() }
            val b = File(dir, EXPORT_NAME).let { !it.exists() || it.delete() }
            return a && b
        }
    }

    /** 「我的」页摘要：大小 + 最近写入时间。 */
    fun summary(): String {
        synchronized(lock) {
            val dir = logDir ?: return "暂无日志"
            val file = File(dir, FILE_NAME)
            if (!file.exists() || file.length() == 0L) return "暂无日志"
            val size = formatSize(file.length())
            val time = shortTimeFormat.format(Date(file.lastModified()))
            return "$size · 最近 $time"
        }
    }

    /**
     * 生成带表头的导出文件（供 FileProvider 分享）。
     * 没有日志时返回 null。
     */
    fun exportFile(header: List<String>): File? {
        synchronized(lock) {
            val dir = logDir ?: return null
            val src = File(dir, FILE_NAME)
            if (!src.exists() || src.length() == 0L) return null
            return try {
                if (!dir.exists()) dir.mkdirs()
                val body = src.readText(Charsets.UTF_8)
                val target = File(dir, EXPORT_NAME)
                val text = buildString {
                    header.forEach { append(it).append('\n') }
                    append("---- 日志开始 ----\n")
                    append(body)
                    if (!body.endsWith('\n')) append('\n')
                }
                target.writeText(text, Charsets.UTF_8)
                target
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
