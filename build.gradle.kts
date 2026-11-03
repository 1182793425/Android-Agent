plugins {
    id("com.android.application") version "9.5.0" apply false
    // Compose 编译器插件版本与 Android Gradle Plugin 内置的 Kotlin 版本一致。
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
