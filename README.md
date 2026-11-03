# Android Agent Lab

## 项目介绍

这是一个用于探索 Android Agent 能力边界的 Kotlin 应用。第一阶段重点是在普通第三方应用权限内，让 Agent 尽可能使用 Android 公开 API 和用户授权能力完成操作，并清楚呈现操作结果与系统限制。

## 第一阶段目标与完成标准

第一阶段不获取 root 权限，也不实现或依赖无障碍服务。目标是在这些约束下，系统梳理并实现普通 Android 应用可通过公开 API、运行时权限和用户确认完成的操作。这里的“尽可能全面”以 Android 对普通应用开放的能力为边界，不绕过系统权限或其他应用的数据隔离。

完成时，应用应达到以下程度：

1. **能力清单**：整理普通应用可用能力的清单，至少记录每项能力对应的 Android API、所需权限或用户确认、实现状态、适用系统版本和已知限制。
2. **可执行的 Agent 工具**：Agent 通过显式注册的工具调用能力；工具参数经过校验，执行步骤有限制，界面能展示调用内容、授权情况、结果或失败原因。
3. **覆盖公开能力**：按能力清单逐项实现普通应用可用的操作，包括 Android 公开 API、运行时权限、系统选择器和 Intent 等交互路径。需要用户选取内容或跳转系统界面的操作，要明确交给用户确认。
4. **权限受控**：敏感能力默认不执行；按 Android 权限模型请求授权，授权可撤销；应用代码在工具执行前强制检查权限，不依赖模型遵守提示词。
5. **明确能力边界**：对普通应用无法完成的操作记录系统限制和原因，不尝试绕过。Agent 不得读取其他应用私有数据、任意控制其他应用界面、执行任意 Shell 或代码，也不得使用 root 或无障碍服务。
6. **可验证**：能力清单中的实现项有测试或真机验证记录；无法实现项有复现条件和限制说明。第一阶段能在 Android 设备上完成一次 Agent 调用公开能力的端到端演示。

第一阶段完成的标准是：能力清单覆盖已调研的普通应用能力；可实现项已封装为受权限检查的 Agent 工具；系统禁止项有清楚的边界说明。

## 第二阶段目标：Root 设备能力

在用户拥有并控制的已 root Android 测试设备上，系统调研开发者借助 root 权限可以扩展出的手机操作与设备能力，并实现可验证的代表性功能。目标是建立尽可能完整的能力清单，而不是宣称所有 Android 设备都能执行完全相同的操作。

第二阶段完成时，应达到以下程度：

1. **扩展能力清单**：对每项能力记录是否需要 root、是否需要无障碍服务、使用的接口或执行方式、适用 Android 版本、Root 管理器和设备差异、风险及验证结果。
2. **受控的特权桥接**：通过明确注册的特权工具调用 root 能力；模型不能直接拼接或执行任意 Shell 命令。参数需校验，高风险或不可逆操作需用户确认，并记录命令类别、授权和结果。
3. **实现并验证可行项**：按清单逐项实现 root 新增的设备能力；对设备或系统不支持、需要其他前提或风险不可接受的项目，记录原因和替代方案。
4. **比较权限路径**：与第一阶段能力对照，标明哪些能力由公开 API、用户授权、无障碍或 root 提供；第二阶段重点验证 root 带来的增量，不默认把无障碍与 root 混为同一种授权。
5. **可恢复和可回归**：对会修改系统状态的功能提供撤销或恢复方案；在已 root 测试设备上记录操作步骤、系统版本和验证结果。

第二阶段仍以用户控制的测试设备为范围。能力清单应区分“root 后可实现”“设备或系统相关”“仍不可行”三类，不绕过用户确认，也不把模型输出直接传给 root Shell。

## 学习资料与项目致谢

### 官方资料

- [Android Developers](https://developer.android.com/)：Android 权限、公开 API、Intent、存储与系统行为文档。
- [Gradle User Manual](https://docs.gradle.org/current/userguide/userguide.html)：Gradle 构建和 Wrapper 文档。

### 项目参考与致谢

感谢以下项目的维护者和贡献者公开分享 Android Agent 的设计与实践。本项目参考其公开文档和项目介绍，学习能力划分、Agent Runtime、工具调用和 Android 系统集成思路；目前没有复制其代码或资源。

- [Eta](https://github.com/Mangi-11/Eta)：参考其 Android 系统级 Agent、工具运行时，以及普通权限与 Root/LSPosed 能力边界的探索。该仓库使用 [PolyForm Noncommercial License 1.0.0](https://github.com/Mangi-11/Eta/blob/main/LICENSE)。
- [Mika](https://github.com/wangzan101/mika)：参考其 Android 端 Agent、应用与网页任务、工具组织和运行时交互设计。该仓库使用 [Apache License 2.0](https://github.com/wangzan101/mika/blob/main/LICENSE)。

本项目如后续直接复用第三方代码、资源或文档，将另行注明来源并遵守对应许可。

## 构建环境版本要求

本文后续列出本项目编译所需的工具与固定版本。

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
