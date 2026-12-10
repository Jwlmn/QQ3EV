plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

import java.util.Properties

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "io.github.qq3.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.qq3.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // AGP 9 起 resValue 需要显式开启（用于注入高德 key）
    buildFeatures {
        compose = true
        resValues = true
    }

    // 从本地 secrets.properties（gitignored）读取高德 key，注入 resValue。
    // secrets.properties 不存在时用占位符，构建仍可通过（地图显示"加载失败"）。
    val secretsFile = rootProject.file("secrets.properties")
    val secrets = Properties().apply {
        if (secretsFile.exists()) secretsFile.inputStream().use { load(it) }
    }
    val amapKey = secrets.getProperty("amap.web.key") ?: "PLACEHOLDER_AMAP_KEY"
    val amapSecurity = secrets.getProperty("amap.web.securityJsCode") ?: "PLACEHOLDER_AMAP_SECURITY"
    // 高德「Web 服务」key：反向地理编码（行驶记录起终点地名）。与 JS API key 不可互换。
    val amapRest = secrets.getProperty("amap.web.restKey") ?: ""

    defaultConfig {
        resValue("string", "amap_web_key_injected", amapKey)
        resValue("string", "amap_web_security_js_code_injected", amapSecurity)
        resValue("string", "amap_rest_key_injected", amapRest)
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.json:json:20240303")
    // shared 模块的 compose 依赖不会自动传递到 app，需显式声明
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation("org.jetbrains.compose.foundation:foundation:1.9.0")
    implementation("org.jetbrains.compose.runtime:runtime:1.9.0")
}
