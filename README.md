# Android 构建环境版本要求

本文列出本项目编译所需的工具与固定版本。

## 固定版本

| 构建组件 | 固定版本 / 要求 |
| --- | --- |
| JDK | Eclipse Temurin 17，Windows x64 ZIP；`JAVA_HOME` 指向解压后的 JDK 根目录 |
| Android Gradle Plugin | 9.5.0 |
| Gradle | 9.6.0，由项目 Gradle Wrapper 固定和调用 |
| Android SDK Platform | API 36（`compileSdk = 36`） |
| Android SDK Build Tools | 36.0.0 |
| Kotlin/JVM 编译目标 | JVM 17；使用 AGP 9.x 内置 Kotlin |
| Android SDK 环境变量 | `ANDROID_HOME` 指向 Android SDK 根目录 |

应用配置固定为 `minSdk = 26`、`targetSdk = 36`。AGP 9.5.0 官方要求 Gradle 9.6.0 和 JDK 17；其支持的最高 API level 为 37，本项目编译目标固定为 API 36。

## 下载来源

- **JDK 17 ZIP（Windows x64）**：[Eclipse Temurin 17 下载页](https://adoptium.net/temurin/releases/?arch=x64&os=windows&pkg=zip&version=17)。解压后手动设置 `JAVA_HOME`，并将 `%JAVA_HOME%\bin` 加入 `Path`。
- **Android CLI（Windows）**：[官方下载安装页](https://developer.android.com/tools/agents/android-cli/download)，用于获取 Android SDK 组件。
- **Gradle 9.6.0**：[官方 binary ZIP](https://services.gradle.org/distributions/gradle-9.6.0-bin.zip)。项目 Wrapper 会自动下载；仅在首次生成 Wrapper 时需要临时使用此发行包。

## Android SDK 必需组件

在仓库根目录的 CMD 或 PowerShell 中由 Android CLI 安装 SDK Platform 和 Build Tools：

```cmd
android sdk install platforms/android-36 build-tools/36.0.0
```

## 生成 Gradle Wrapper

Gradle Wrapper 不是单独下载的工具。当前目录还没有 Gradle build 文件，因此不能直接运行 `:wrapper`。在仓库根目录先初始化一个 Kotlin DSL Gradle build：

```cmd
"%GRADLE_HOME%\bin\gradle.bat" init --type basic --dsl kotlin --project-name agent
```

Gradle Init 会询问两次：

1. `Continue? (default: no) [yes, no]`：输入 `yes` 并回车，确认在已有 README 和脚本的目录中继续初始化。
2. `Generate build using new APIs and behavior? (default: no) [yes, no]`：输入 `no` 并回车，或直接按 Enter 使用默认的稳定行为。

Gradle Init 会创建 Gradle 设置文件和 Wrapper。由于调用的是已安装的 Gradle 9.6.0，生成的 Wrapper 也使用 9.6.0。确认 `gradle/wrapper/gradle-wrapper.properties` 中的发行版为 `gradle-9.6.0-bin.zip`，并将 `gradlew.bat`、`gradlew` 和 `gradle/wrapper/` 提交到 Git。Android 应用模块的 Gradle 配置创建完成后，再通过 `gradlew.bat` 构建应用。

## 项目版本锁定位置

- 根目录 `build.gradle.kts`：Android Gradle Plugin `9.5.0`
- `gradle/wrapper/gradle-wrapper.properties`：Gradle Wrapper `9.6.0`
- `app/build.gradle.kts`：`compileSdk = 36`、`buildToolsVersion = "36.0.0"`、`minSdk = 26`、`targetSdk = 36`
- Kotlin 编译目标：JVM 17

## 编译

双击根目录的 `check-environment.bat` 查看环境版本；也可在仓库根目录运行后续构建命令：

```powershell
.\gradlew.bat assembleDebug
```

## 官方兼容资料

- [AGP 9.5.0 兼容要求](https://developer.android.com/build/releases/agp-9-5-0-release-notes)
- [AGP 与 Gradle 版本对应表](https://developer.android.com/build/releases/about-agp)
- [AGP 内置 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Android CLI 下载](https://developer.android.com/tools/agents/android-cli/download)
- [Android SDK 环境变量](https://developer.android.com/tools/variables)
