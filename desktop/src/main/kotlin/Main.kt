import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.datlag.kcef.KCEF
import io.github.qq3.shared.FileSessionStore
import io.github.qq3.shared.MacNotifier
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.platform.DesktopTripStore
import io.github.qq3.shared.platform.KcefState
import io.github.qq3.shared.ui.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties

/**
 * 高德密钥：根目录 secrets.properties（gitignored），缺失时占位符（地图显示加载失败）。
 *
 * 返回三元组：JS API key、安全密钥、Web 服务 key（最后一项供反向地理编码，
 * 类型与 JS key 不同，不可互换）。
 */
private fun loadAmapSecrets(): Triple<String, String, String> {
    val file = File("secrets.properties")
    val props = Properties()
    if (file.exists()) file.inputStream().use { props.load(it) }
    return Triple(
        props.getProperty("amap.web.key") ?: "PLACEHOLDER_AMAP_KEY",
        props.getProperty("amap.web.securityJsCode") ?: "PLACEHOLDER_AMAP_SECURITY",
        props.getProperty("amap.web.restKey") ?: "",
    )
}

fun main() = application {
    val dir = remember { File(System.getProperty("user.home"), ".chery-qq3") }
    val store = remember { FileSessionStore(File(dir, "session.json")) }
    // 行程本地库：历史行程与地名缓存落盘，避免厂商 7 天窗口过期后丢失
    val tripStore = remember { DesktopTripStore(File(dir, "trips.db")) }
    val repo = remember {
        QQ3Repository(store = store, tripStore = tripStore)
    }
    val (amapKey, amapSecurity, amapRest) = remember { loadAmapSecrets() }

    // KCEF 初始化：首次运行自动从 GitHub 下载 Chromium 组件到用户目录，
    // 下载进度窗口内展示；完成后置 ready，轨迹地图才创建 WebView。
    var kcefDownloading by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            KCEF.init(
                builder = {
                    installDir(File(System.getProperty("user.home"), ".chery-qq3/kcef-bundle"))
                    progress {
                        onDownloading { kcefDownloading = it }
                        onInitialized { KcefState.isReady = true }
                    }
                    settings { cachePath = File(System.getProperty("user.home"), ".chery-qq3/kcef-cache").absolutePath }
                },
                onError = { it?.printStackTrace() },
                onRestartRequired = { KcefState.isReady = true },
            )
        }
    }

    Window(
        onCloseRequest = {
            kotlinx.coroutines.runBlocking { KCEF.disposeBlocking() }
            exitApplication()
        },
        title = "奇瑞 QQ3 EV",
        state = rememberWindowState(width = 460.dp, height = 820.dp),
    ) {
        if (!KcefState.isReady) {
            // KCEF 下载/初始化中：显示进度，App 本体照常渲染被覆盖前先等
            Box(
                androidx.compose.ui.Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (kcefDownloading > 0f && kcefDownloading < 1f) {
                    Text("地图组件下载中 ${(kcefDownloading * 100).toInt()}%")
                } else {
                    CircularProgressIndicator()
                }
            }
        } else {
            // 主题由 App() 内部的 QQ3Theme 提供
            // macOS 无系统返回手势，二级页顶栏保留显式返回按钮
            App(
                repo,
                MacNotifier(),
                showBackButton = true,
                amapKey = amapKey,
                amapSecurityJsCode = amapSecurity,
                amapRestKey = amapRest,
            )
        }
    }
}
