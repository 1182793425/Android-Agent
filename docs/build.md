# 构建与调试

[返回项目首页](../README.md)

## 环境

| 组件 | 仓库配置 | 配置位置 |
| --- | --- | --- |
| JDK / JVM 目标 | 17 | `app/build.gradle.kts` |
| Android Gradle Plugin | 9.5.0 | `build.gradle.kts` |
| Gradle Wrapper | 9.6.0 | `gradle/wrapper/gradle-wrapper.properties` |
| Android SDK | compileSdk / targetSdk 36，minSdk 26 | `app/build.gradle.kts` |
| Build Tools | 36.0.0 | `app/build.gradle.kts` |

Windows 可使用 [Temurin JDK 17 ZIP](https://adoptium.net/temurin/releases/?arch=x64&os=windows&pkg=zip&version=17) 与 [Android CLI](https://developer.android.com/tools/agents/android-cli/download)。设置 `JAVA_HOME`、`ANDROID_HOME`，将 JDK 的 `bin` 和 SDK 的 `platform-tools` 加入 `Path`。

安装 SDK 组件：

```powershell
android sdk install platforms/android-36 build-tools/36.0.0 platform-tools
```

仓库已有 Wrapper，不需要重新运行 `gradle init` 或自行安装其他 Gradle 版本。可双击根目录 `check-environment.bat` 检查环境。

## 编译

在仓库根目录执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。仅检查 Kotlin 编译及 UI 样式时使用：

```powershell
.\gradlew.bat :app:compileDebugKotlin --offline --console=plain
```

离线构建要求依赖已缓存；缺少依赖时先联网完成一次构建。`.gradle/`、`.kotlin/`、`build/` 和 `app/build/` 为生成目录，不手动维护或提交。

## USB 安装与启动

以下操作由开发者手动执行；AI 执行范围见 [AGENTS.md](../AGENTS.md#编译与实机验证)。

1. 手机开启开发者选项与 USB 调试，使用数据线连接并解锁。
2. 接受手机上的调试授权，执行 `adb devices -l`，确认状态为 `device`。`unauthorized` 表示尚未授权；列表为空时检查数据线和驱动。
3. 运行根目录 `build-install-run.bat`，自动构建、覆盖安装并启动，任一步失败会停止。

也可逐步执行：

```powershell
.\gradlew.bat :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.agentlab.bex/.layer01_execution.MainActivity
```

## 官方资料

- [AGP 版本与兼容要求](https://developer.android.com/build/releases/about-agp)
- [AGP 内置 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [SDK 环境变量](https://developer.android.com/tools/variables)
- [Gradle Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html)
