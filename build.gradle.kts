// 版本目录：集中管理，避免各模块不一致
object Versions {
    /**
     * ⚠️ 这几个版本被 Haze（液态玻璃）的硬性依赖锁死了，不要单独调其中一个：
     *
     * - Haze 2.0.0-alpha04 编译于 Compose Multiplatform 1.11.1
     * - CMP 1.11.1 传递依赖 androidx.compose 1.11.x → 要求 AGP ≥ 8.6、compileSdk ≥ 35
     * - 但 haze / haze-glass 自身的 AAR 声明了 minCompileSdk=37，
     *   而 AGP 8.x 最高只支持 compileSdk 36 → 因此 AGP 必须是 9.1+
     * - AGP 9.1 要求 Gradle ≥ 9.3.1（本项目用 9.9.1）
     * - 若把 CMP 升到 1.12.x，会拉入 androidx.compose 1.12.1，
     *   它同样要求 AGP 9.1 + compileSdk 37（与现状一致，但会连带更多升级面）
     *
     * 升级 Haze 之前，请先确认这条链上每一环都还能一起走。
     */
    const val kotlin = "2.4.21"
    const val compose = "1.11.1"
    const val agp = "9.1.0"
    const val jvmTarget = "17"

    /** 液态玻璃库版本；haze 与 haze-glass 必须同版本 */
    const val haze = "2.0.0-alpha04"
}

plugins {
    kotlin("jvm") version "2.4.21" apply false
    kotlin("android") version "2.4.21" apply false
    kotlin("multiplatform") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.compose") version "1.11.1" apply false
    id("com.android.library") version "9.1.0" apply false
    id("com.android.application") version "9.1.0" apply false
}
