// 纯 JVM 库：Android 端通过 compileOnly 引用 org.json。
// 注意 org.json 在 Android 上由平台提供，故用 compileOnly，避免 APK 内重复类。
plugins {
    kotlin("jvm")
    `java-library`
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    compileOnly("org.json:json:20240303")
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test> {
    // 上游测试用例用相对路径读取协议 JSON
    workingDir = projectDir
}
