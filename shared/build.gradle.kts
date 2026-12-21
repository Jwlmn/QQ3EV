plugins {
    kotlin("multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    androidTarget {
        // 与根 build.gradle.kts 的 Versions.jvmTarget 保持一致；否则 Kotlin 2.4
        // 会按当前 JDK 默认值产出更高版本字节码，Robolectric 无法加载。
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                // 提供 ByteArray.decodeToImageBitmap()，用于渲染验证码图片
                implementation(compose.components.resources)
                // 液态玻璃：haze 提供背景捕获与模糊管线，haze-glass 提供折射/镜面高光材质。
                // 两者版本必须一致；版本组合的约束链见根 build.gradle.kts 的 Versions 注释。
                implementation("dev.chrisbanes.haze:haze:2.0.0-alpha04")
                implementation("dev.chrisbanes.haze:haze-glass:2.0.0-alpha04")
            }
        }

        val androidMain by getting {
            dependencies {
                // PlatformBackHandler 桥接 androidx.activity.compose.BackHandler
                implementation("androidx.activity:activity-compose:1.9.3")
                // 应用锁：BiometricPrompt（指纹/面容）+ 系统锁屏密码兜底
                implementation("androidx.biometric:biometric:1.4.0")
                // 生命周期门控：车况自动同步要「退到后台就停」，
                // 用 repeatOnLifecycle + LocalLifecycleOwner。
                // activity-compose 只传递引入 lifecycle-runtime，不含 compose 侧封装。
                implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            }
        }

        val androidInstrumentedTest by getting {
            // no-op：当前无 instrumented 测试
        }

        /**
         * JVM 单元测试（Robolectric）。
         *
         * 放在 androidUnitTest 而不是 commonTest，因为要用到：
         * - 真实 SQLite（`android.database.sqlite`，Robolectric 提供）
         * - org.json（Android 平台类，单元测试需显式引入）
         * - java.io.File（临时库文件）
         */
        val androidUnitTest by getting {
            dependencies {
                implementation(kotlin("test"))
                // 4.18.1 使用 ASM 9.11.1，可读取 JDK 27 的 class 文件；
                // 4.14.1 在 Java 27 下会报 Unsupported class file major version。
                implementation("org.robolectric:robolectric:4.18.1")
                implementation("androidx.test:core:1.6.1")
                implementation("org.json:json:20240303")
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
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.jvmArgs(
                    "-Xmx2g",
                    // Robolectric 在 Java 17+ 需要访问 JDK 内部 API，官方要求：
                    // https://robolectric.org/getting-started/#running-with-java-17-and-higher
                    "--add-opens=java.base/java.lang=ALL-UNNAMED",
                    "--add-opens=java.base/java.util=ALL-UNNAMED",
                    "--add-opens=java.base/java.io=ALL-UNNAMED",
                    "--add-opens=java.base/java.net=ALL-UNNAMED",
                    "--add-opens=java.base/java.security=ALL-UNNAMED",
                    "--add-opens=java.base/java.text=ALL-UNNAMED",
                    "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                    "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                    "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
                )
            }
        }
    }
}
