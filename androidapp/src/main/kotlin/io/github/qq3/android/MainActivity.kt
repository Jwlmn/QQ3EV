package io.github.qq3.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import io.github.qq3.shared.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as QQ3App).repo
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                App(repo)
            }
        }
    }
}
