# BEX

BEX（Boundary Explorer）是一个探索 Android 能力边界的 Agent 应用。

## 项目介绍

这是一个用于探索 Android Agent 能力边界的 Kotlin 应用。第一阶段重点是在普通第三方应用权限内，让 Agent 尽可能使用 Android 公开 API 和用户授权能力完成操作，并清楚呈现操作结果与系统限制。

## 项目原则：应用本体与可选环境分开

应用安装包只包含 Agent 本体和运行它必需的内容，不预先塞入大型 Linux rootfs、模型或其他可选运行环境。需要额外环境或资源时，由用户按需选择是否下载和安装；未选择时，不在后台自动下载。下载前应说明资源用途、大小和来源，并提供查看、移除与重新安装的方式。

这样用户可以先安装并使用应用本体，再自行决定是否启用需要额外下载的能力；安装包体积和额外存储占用由用户选择的功能决定。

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
android sdk install platforms/android-36 build-tools/36.0.0 platform-tools
```

`platform-tools` 包含 ADB。安装后将 `%ANDROID_HOME%\platform-tools` 加入用户 `Path`，重新打开终端。

## Gradle Wrapper

仓库已经包含 Gradle Wrapper 和 Android 应用模块，无需再次运行 `gradle init`。在仓库根目录使用 `gradlew.bat` 构建应用。

## 项目版本锁定位置

- 根目录 `build.gradle.kts`：Android Gradle Plugin `9.5.0`
- `gradle/wrapper/gradle-wrapper.properties`：Gradle Wrapper `9.6.0`
- `app/build.gradle.kts`：`compileSdk = 36`、`buildToolsVersion = "36.0.0"`、`minSdk = 26`、`targetSdk = 36`
- Kotlin 编译目标：JVM 17

## 编译

双击根目录的 `check-environment.bat` 查看环境版本；也可在仓库根目录运行后续构建命令：

```cmd
gradlew.bat :app:assembleDebug
```

## Windows USB 在线调试

### 手机准备

1. 在手机“设置 → 关于手机”中连续点击“版本号”，开启开发者选项。不同品牌的菜单名称和位置可能略有差异。
2. 在开发者选项中开启“USB 调试”。
3. 用支持数据传输的 USB 线连接电脑并解锁手机；如果手机询问 USB 用途，选择文件传输。
4. 手机上出现“允许 USB 调试”提示时，核对电脑 RSA 指纹并点“允许”。

### 检查连接

重新打开 CMD，在仓库目录运行：

```cmd
adb --version
adb devices -l
```
或者直接运行：

```cmd
adb --version && adb devices -l
```

设备状态应显示为 `device`。若显示 `unauthorized`，解锁手机并接受授权提示；若列表为空，检查数据线、USB 调试开关以及 Windows 手机 USB 驱动。

### 构建、安装并启动 BEX

确认设备状态为 `device` 后，在仓库根目录运行：

```cmd
gradlew.bat :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.agentlab.bex/.MainActivity
```
或者直接运行：

```cmd
gradlew.bat :app:assembleDebug && adb install -r app\build\outputs\apk\debug\app-debug.apk && adb shell am start -n com.agentlab.bex/.MainActivity
```

## 官方兼容资料

- [AGP 9.5.0 兼容要求](https://developer.android.com/build/releases/agp-9-5-0-release-notes)
- [AGP 与 Gradle 版本对应表](https://developer.android.com/build/releases/about-agp)
- [AGP 内置 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Android CLI 下载](https://developer.android.com/tools/agents/android-cli/download)
- [Android SDK 环境变量](https://developer.android.com/tools/variables)

## 项目目录结构

```text
.
├─ app/                              Android 应用模块
│  ├─ build.gradle.kts               应用包名、SDK 版本和模块构建设置
│  └─ src/main/
│     ├─ AndroidManifest.xml         应用名称、图标、入口组件和权限声明
│     ├─ java/com/agentlab/bex/      Kotlin/Java 源码（目录名 java 也用于 Kotlin）
│     │  └─ MainActivity.kt          当前启动页面
│     └─ res/                        Android 图片、颜色等应用资源
│        ├─ drawable/                启动图标的矢量前景
│        ├─ mipmap-anydpi-v26/        Android 自适应启动图标
│        └─ values/                  颜色等 XML 值
├─ assets/branding/                  设计源文件；当前 SVG 不会自动打进 APK
├─ gradle/wrapper/                   Gradle Wrapper 版本配置和启动程序
├─ .gradle/、.kotlin/                构建工具生成的缓存，不手动编辑
├─ app/build/、build/                构建输出和中间文件，不手动编辑
├─ settings.gradle.kts               项目名称、模块清单和仓库地址
├─ build.gradle.kts                  根项目使用的构建插件版本
├─ gradle.properties                 Gradle 全局构建选项
├─ gradle/libs.versions.toml         第三方依赖版本目录，目前尚未配置依赖
├─ gradlew.bat、gradlew              Windows 和类 Unix 系统的 Wrapper 启动脚本
├─ check-environment.bat             Windows 编译环境检查脚本
├─ README.md                         项目说明和开发指南
├─ .gitignore                        Git 忽略规则
└─ .gitattributes                    Git 文件格式规则
```

### 常见文件的作用

- `MainActivity.kt`：当前应用启动后显示的页面。Android 系统会根据 Manifest 中的启动声明打开它。
- `AndroidManifest.xml`：声明应用组件、桌面名称、图标和所需权限。新增 Android 组件或权限时通常要检查这里。
- `app/build.gradle.kts`：设置 `applicationId`（安装到手机上的应用标识）、`namespace`（代码和资源使用的命名空间）、最低系统版本及编译版本。
- `settings.gradle.kts`：告诉 Gradle 项目由哪些模块组成；目前只有 `app`。
- 根目录 `build.gradle.kts`：固定 Android Gradle Plugin 版本；模块自己的构建细节放在 `app/build.gradle.kts`。
- `gradle/wrapper/` 和 `gradlew.bat`：让项目使用仓库固定的 Gradle 版本，不依赖电脑上另装的 Gradle。
- `res/`：Android 编译识别的应用资源。需要显示在应用中的图标、颜色、文字等放在这里。
- `assets/branding/bex-logo.svg`：可编辑的 SVG 矢量原稿；启动器使用的是 `res/` 里的 Android 图标资源。
- `.git/`：Git 自己维护的版本记录，不要手动修改。`build/` 和缓存目录可由构建重新生成，也不应提交。

## Android 代码风格与目录约定

### 编码原则

1. **职责清楚**：一个类或文件专注一件事。Activity 负责接入 Android 生命周期和显示界面，不把 Agent 执行、权限决策、文件存储都塞进 Activity。
2. **权限在代码里把关**：每个工具都明确注册、校验参数，并在执行前检查 Android 权限；不能只靠提示词要求模型“不要越权”。有影响的操作向用户说明并取得所需授权。
3. **状态和界面分开**：界面展示状态并传递用户操作；Agent 运行逻辑、Android 系统调用和数据保存分别由各自组件负责。不要把需要长期保存的数据只放在 Activity 变量里，因为系统可能销毁并重建 Activity。
4. **按需分层**：先采用 UI 和 data 两个基本边界；只有业务逻辑变复杂或需要复用时，再增加 domain/use case 层。不要为了看起来“架构完整”而预先创建大量空类和目录。
5. **异步工作不阻塞界面**：网络、文件和耗时系统操作不能卡住主线程；后续引入协程时，使用受生命周期管理的协程作用域，并向界面返回明确的进行中、成功或失败状态。
6. **失败要说清楚**：区分用户未授权、系统不支持、用户取消和真正错误；不给失败操作伪造成功结果，也不静默忽略错误。

这与 Android 官方建议的关注点分离、UI/data 分层相符；domain 层按复杂度选用，而非强制添加。[Android 应用架构指南](https://developer.android.com/topic/architecture) · [Kotlin 编码约定](https://kotlinlang.org/docs/coding-conventions.html)

### 命名约定

- 包名全部小写，并与磁盘目录对应：`com.agentlab.bex.agent.tools` 对应 `com/agentlab/bex/agent/tools/`。
- 类和对象用大驼峰：`MainActivity`、`ToolRegistry`；Kotlin 文件名通常与主要类名一致，例如 `ToolRegistry.kt`。
- 函数、变量和属性用小驼峰：`registerTool()`、`permissionState`。
- 常量用大写字母和下划线：`DEFAULT_TIMEOUT_MS`。
- 名称表达具体用途；避免用 `Utils`、`Manager` 这类看不出职责的泛称。

### 随项目成长的源码目录建议

目前应用只有一个启动页面，保持简单即可。功能增加后，可在 `app/src/main/java/com/agentlab/bex/` 下逐步按职责整理：

```text
com/agentlab/bex/
├─ ui/                  页面、界面状态和界面事件
│  ├─ home/
│  └─ capabilities/
├─ agent/               Agent 编排和上下文管理
│  ├─ runtime/
│  ├─ context/
│  └─ tools/             明确注册的 Agent 工具
├─ data/                本地存储和 Repository（数据访问入口）
├─ platform/            Android 系统 API、权限和设备能力适配
└─ core/                多处共用的小型基础类型和结果类型
```

新功能先放在对应职责目录；只有不同功能确实共享实现时才提取到 `core/`。一个 Gradle `app` 模块足够开始，等代码边界和依赖关系稳定后再考虑拆成多个 Gradle 模块。`domain/` 也只在复杂业务规则需要复用时添加。
