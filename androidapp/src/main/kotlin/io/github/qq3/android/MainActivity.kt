package io.github.qq3.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.qq3.shared.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as QQ3App).repo
        setContent {
            // 主题由 App() 内部的 QQ3Theme 提供
            App(repo, AndroidNotifier(this))
        }
    }
}
