package io.github.qq3.android

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import io.github.qq3.shared.AppLock
import io.github.qq3.shared.VoiceCommand
import io.github.qq3.shared.VoiceRequest
import io.github.qq3.shared.WearRemoteSettings
import io.github.qq3.shared.ui.App
import io.github.qq3.android.wear.WearPermissionRequester

// androidx.biometric 的 BiometricPrompt 要求宿主是 FragmentActivity
class MainActivity : FragmentActivity() {
    private lateinit var appLock: AppLock
    /** 语音入口待执行请求；由 AppContent 消费后置空。 */
    private val pendingVoiceRequest = mutableStateOf<VoiceRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 边到边：让内容（含底部玻璃导航栏）铺到屏幕最底部。
        //
        // 现代手机底部有手势小白条，若不开边到边，导航栏会被顶到小白条上方，
        // 玻璃就铺不满，底部会露出一条与内容无关的空白带。
        //
        // 这里显式指定浅色系统栏样式：
        // - statusBar/navigationBar 都透明，由页面自己画背景
        // - darkScrim 用透明色，避免系统在导航栏区域叠一层灰
        // - 图标用深色（SystemBarStyle.light），配合白底才看得清
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // 只有首次创建才处理启动 intent：进程被回收后重建时 savedInstanceState 非空，
        // 若再次执行同一个 deep link 会把车控重复下发一遍。
        if (savedInstanceState == null) handleVoiceIntent(intent)
        val repo = (application as QQ3App).repo
        appLock = AppLock(this)
        // 冷启动时若已开启应用锁，先把窗口标成安全窗口，避免最近任务预览露出内容
        if (appLock.enabled) appLock.setSecureWindow(true)
        setContent {
            // 主题由 App() 内部的 QQ3Theme 提供
            // Android 用系统边缘内滑手势返回，顶栏不显示返回按钮
            App(
                repo,
                AndroidNotifier(this),
                appLock = appLock,
                voiceRequest = pendingVoiceRequest.value,
                onVoiceRequestConsumed = { pendingVoiceRequest.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVoiceIntent(intent)
    }

    /**
     * 解析小爱同学等外部入口发来的 deep link。
     *
     * 解析失败（非 qq3://control/air_on|air_off）直接忽略；成功后清掉 intent 的 data，
     * 避免 Activity 重建时同一条指令再执行一次。
     */
    private fun handleVoiceIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val action = VoiceCommand.parse(intent.dataString) ?: return
        intent.data = null
        pendingVoiceRequest.value = VoiceRequest(
            action = action,
            requestedAt = System.currentTimeMillis(),
        )
    }

    override fun onStop() {
        super.onStop()
        // 切到后台的瞬间同步加 FLAG_SECURE：Compose 的重组是异步的，
        // 等它渲染锁屏层可能已经晚于系统抓取最近任务快照。
        if (appLock.enabled) appLock.setSecureWindow(true)
    }

    override fun onResume() {
        super.onResume()
        // 手环 / 手表远控开启时，在前台 Activity 里补一次小米穿戴权限申请
        if (WearRemoteSettings(this).enabled) {
            WearPermissionRequester.requestIfNeeded(this)
        }
    }
}
