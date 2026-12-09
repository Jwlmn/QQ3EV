package io.github.qq3.shared

import java.io.File

/**
 * macOS 通知实现。
 *
 * 用 `osascript -e 'display notification ...'` 调系统通知中心。
 * 不走第三方依赖，也不需要在 App 里申请权限。
 *
 * 注意：字符串要转义，否则标题里的引号会破坏 AppleScript 语法。
 */
class MacNotifier : Notifier {

    override fun notify(alert: VehicleAlert) {
        val title = escape("奇瑞 QQ3 · ${alert.kind.title}")
        val body = escape(alert.detail)
        runCatching {
            ProcessBuilder(
                "osascript",
                "-e",
                "display notification \"$body\" with title \"$title\"",
            ).redirectErrorStream(true).start()
        }
    }

    /** AppleScript 字符串里的双引号与反斜杠需转义 */
    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")
}

/**
 * 会话存储：受限权限文件。
 *
 * 非 Keychain 实现，仅用于本地自用。
 * 若要分发应改用 Security.framework 的 SecItem*。
 */
class FileSessionStore(private val file: File) : SessionStore {
    override fun load(): String? =
        if (file.exists()) runCatching { file.readText() }.getOrNull() else null

    override fun save(json: String) {
        file.parentFile?.mkdirs()
        file.writeText(json)
        file.setReadable(false, false)
        file.setReadable(true, true)
        file.setWritable(false, false)
        file.setWritable(true, true)
    }

    override fun clear() {
        if (file.exists()) file.delete()
    }
}
