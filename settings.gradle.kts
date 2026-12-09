pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // KCEF（桌面 WebView）的 jogamp 依赖仓库
        maven("https://jogamp.org/deployment/maven")
    }
}

rootProject.name = "chery-qq3"

include(":sdk", ":shared", ":desktop", ":androidapp")
