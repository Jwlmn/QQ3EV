package io.github.qq3.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import io.github.qq3.shared.AppLock
import io.github.qq3.shared.WearRemoteSettings
import io.github.qq3.shared.ui.App
import io.github.qq3.android.wear.WearPermissionRequester

// androidx.biometric 的 BiometricPrompt 要求宿主是 FragmentActivity
class MainActivity : FragmentActivity() {
    private lateinit var appLock: AppLock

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
        val repo = (application as QQ3App).repo
        appLock = AppLock(this)
        // 冷启动时若已开启应用锁，先把窗口标成安全窗口，避免最近任务预览露出内容
        if (appLock.enabled) appLock.setSecureWindow(true)
        // 天地图 key：构建期由 secrets.properties 注入 resValue（gitignored，不入库）
        // Web Key：浏览器端类型，WebView 里的 JS API 4.0 地图
        val tiandituWebKey = getString(
            resources.getIdentifier("tianditu_web_key_injected", "string", packageName),
        )
        // Android Key：Android 平台类型，行程记录起终点地名反查
        val tiandituAndroidKey = getString(
            resources.getIdentifier("tianditu_android_key_injected", "string", packageName),
        )
        setContent {
            // 主题由 App() 内部的 QQ3Theme 提供
            // Android 用系统边缘内滑手势返回，顶栏不显示返回按钮
            App(
                repo,
                AndroidNotifier(this),
                tiandituWebKey = tiandituWebKey,
                tiandituAndroidKey = tiandituAndroidKey,
                appLock = appLock,
            )
        }
    }

    override fun onStop() {
        super.onStop()
        // 切到后台的瞬间同步加 FLAG_SECURE：Compose 的重组是异步的，
        // 等它渲染锁屏层可能已经晚于系统抓取最近任务快照。
        if (appLock.enabled) appLock.setSecureWindow(true)
    }

    override fun onResume() {
        super.onResume()
        // 手环远控开启时，在前台 Activity 里补一次小米穿戴权限申请
        if (WearRemoteSettings(this).enabled) {
            WearPermissionRequester.requestIfNeeded(this)
        }
    }
}
