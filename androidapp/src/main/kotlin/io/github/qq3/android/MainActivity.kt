package io.github.qq3.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.qq3.shared.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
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
                showBackButton = false,
                amapKey = amapKey,
                amapSecurityJsCode = amapSecurity,
                amapRestKey = amapRest,
            )
        }
    }
}
