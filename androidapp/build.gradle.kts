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

    // AGP 9 起 resValue 需要显式开启（用于注入天地图 key）
    buildFeatures {
        compose = true
        resValues = true
    }

    // 从本地 secrets.properties（gitignored）读取天地图 key，注入 resValue。
    // secrets.properties 不存在时用占位符，构建仍可通过（地图显示"加载失败"）。
    val secretsFile = rootProject.file("secrets.properties")
    val secrets = Properties().apply {
        if (secretsFile.exists()) secretsFile.inputStream().use { load(it) }
    }
    // 天地图 Key（本地 secrets.properties，不入库）：
    // - Web Key：WebView 里的 JS API 4.0 地图（浏览器端类型）
    // - Android Key：App 原生逆地理编码（Android 平台类型）
    val tiandituWebKey = secrets.getProperty("tianditu.web.key") ?: ""
    val tiandituAndroidKey = secrets.getProperty("tianditu.android.key") ?: ""

    // Release 签名：路径/密码从本地 secrets.properties 读取，不入库。
    // 查看 SHA1：./gw :androidapp:signingReport
    val releaseKeystorePath = secrets.getProperty("release.keystore.path")
        ?: (System.getProperty("user.home") + "/chery-release.jks")
    val releaseKeystoreFile = file(releaseKeystorePath)
    val releaseStorePassword = secrets.getProperty("release.keystore.password")
    val releaseKeyAlias = secrets.getProperty("release.key.alias") ?: "qq3"
    val releaseKeyPassword = secrets.getProperty("release.key.password") ?: releaseStorePassword
    val releaseSigningReady = releaseKeystoreFile.isFile &&
        !releaseStorePassword.isNullOrBlank() &&
        releaseKeyAlias.isNotBlank()

    defaultConfig {
        resValue("string", "tianditu_web_key_injected", tiandituWebKey)
        resValue("string", "tianditu_android_key_injected", tiandituAndroidKey)
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseSigningReady) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                logger.warn(
                    "Release signing is not configured: set release.keystore.password " +
                        "in secrets.properties and ensure the keystore exists. " +
                        "Release APK will be unsigned.",
                )
            }
        }
    }
}

dependencies {
    implementation(project(":shared"))
    // 小米穿戴第三方 APP 能力开放 SDK（官方 interconnect demo 提供，本地 AAR）
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))
    implementation("androidx.activity:activity-compose:1.9.3")
    // MainActivity 需要继承 FragmentActivity，供 androidx.biometric 的 BiometricPrompt 使用
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.json:json:20240303")
    // shared 模块的 compose 依赖不会自动传递到 app，需显式声明
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation("org.jetbrains.compose.foundation:foundation:1.9.0")
    implementation("org.jetbrains.compose.runtime:runtime:1.9.0")
}
