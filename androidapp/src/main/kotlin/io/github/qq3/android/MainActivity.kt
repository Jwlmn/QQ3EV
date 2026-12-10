package io.github.qq3.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.qq3.shared.ui.App

class MainActivity : ComponentActivity() {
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
        // 高德 key：构建期由 secrets.properties 注入 resValue（gitignored，不入库）
        val amapKey = getString(
            resources.getIdentifier("amap_web_key_injected", "string", packageName),
        )
        val amapSecurity = getString(
            resources.getIdentifier("amap_web_security_js_code_injected", "string", packageName),
        )
        // 「Web 服务」类型 key：行驶记录起终点地名反查（与 JS key 类型不同，不可互换）
        val amapRest = getString(
            resources.getIdentifier("amap_rest_key_injected", "string", packageName),
        )
        setContent {
            // 主题由 App() 内部的 QQ3Theme 提供
            // Android 用系统边缘内滑手势返回，顶栏不显示返回按钮
            App(
                repo,
                AndroidNotifier(this),
                amapKey = amapKey,
                amapSecurityJsCode = amapSecurity,
                amapRestKey = amapRest,
            )
        }
    }
}
