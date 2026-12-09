import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.SessionStore
import io.github.qq3.shared.ui.App
import java.io.File

/**
 * macOS 凭据存储：写入用户目录下的受限权限文件。
 *
 * 注意：这不是 macOS Keychain，仅用于本地自用。若要分发，
 * 应改用 Keychain（Security.framework 的 SecItemAdd/SecItemCopyMatching）。
 */
private class FileSessionStore(private val file: File) : SessionStore {
    override fun load(): String? =
        if (file.exists()) runCatching { file.readText() }.getOrNull() else null

    override fun save(json: String) {
        file.parentFile?.mkdirs()
        file.writeText(json)
        // 仅本人可读
        file.setReadable(false, false)
        file.setReadable(true, true)
        file.setWritable(false, false)
        file.setWritable(true, true)
    }

    override fun clear() {
        if (file.exists()) file.delete()
    }
}

fun main() = application {
    val store = remember {
        val dir = File(System.getProperty("user.home"), ".chery-qq3")
        FileSessionStore(File(dir, "session.json"))
    }
    val repo = remember { QQ3Repository(store) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "奇瑞 QQ3 EV",
        state = rememberWindowState(width = 460.dp, height = 820.dp),
    ) {
        MaterialTheme(colorScheme = lightColorScheme()) {
            App(repo)
        }
    }
}
