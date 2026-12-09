plugins {
    kotlin("multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    androidTarget()
    jvm("desktop")

    sourceSets {
        // 中间源集：Android 与 Desktop 都能用 org.json / SDK，
        // 但 commonMain 不能（KMP 平台无关约束）。
        val jvmCommon by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(project(":sdk"))
                implementation("org.json:json:20240303")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            }
        }

        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                // 提供 ByteArray.decodeToImageBitmap()，用于渲染验证码图片
                implementation(compose.components.resources)
            }
        }

        val androidMain by getting {
            dependsOn(jvmCommon)
            dependencies {
                // PlatformBackHandler 桥接 androidx.activity.compose.BackHandler
                implementation("androidx.activity:activity-compose:1.9.3")
            }
        }

        val androidInstrumentedTest by getting {
            // no-op：当前无 instrumented 测试
        }

        val desktopMain by getting {
            dependsOn(jvmCommon)
            dependencies {
                implementation(compose.desktop.currentOs)
                // 桌面 WebView（KCEF）：行驶记录轨迹地图
                implementation("io.github.kevinnzou:compose-webview-multiplatform:2.0.3")
                // 桌面端行程本地库（Android 用系统内置 SQLite，无需此依赖）
                implementation("org.xerial:sqlite-jdbc:3.47.1.0")
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

android {
    namespace = "io.github.qq3.shared"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
