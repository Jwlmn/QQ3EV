// 版本目录：集中管理，避免各模块不一致
object Versions {
    const val kotlin = "2.2.20"
    const val compose = "1.9.0"
    const val agp = "8.9.2"
    const val jvmTarget = "17"
}

plugins {
    kotlin("jvm") version "2.2.20" apply false
    kotlin("android") version "2.2.20" apply false
    kotlin("multiplatform") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
    id("org.jetbrains.compose") version "1.9.0" apply false
    id("com.android.library") version "8.9.2" apply false
    id("com.android.application") version "8.9.2" apply false
}
