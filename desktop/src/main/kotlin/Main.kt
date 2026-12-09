import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.qq3.shared.FileSessionStore
import io.github.qq3.shared.MacNotifier
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.ui.App
import java.io.File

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
        // 主题由 App() 内部的 QQ3Theme 提供
        // macOS 无系统返回手势，二级页顶栏保留显式返回按钮
        App(repo, MacNotifier(), showBackButton = true)
    }
}
