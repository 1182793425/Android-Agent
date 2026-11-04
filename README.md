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

也可以直接双击仓库根目录的 `build-install-run.bat`，或在仓库根目录的 PowerShell 中执行：

```powershell
.\build-install-run.bat
```

脚本自动切换到项目根目录，依次执行 Debug 构建、ADB 覆盖安装和启动 BEX；任一步失败都会停止后续操作，最后保留窗口供查看结果。运行前需连接手机、开启 USB 调试并完成授权，且 `adb devices -l` 中的设备状态应为 `device`。此脚本由开发者手动运行，AI 不会因脚本存在而自动执行实机操作。

确认设备状态为 `device` 后，在仓库根目录运行：

```cmd
gradlew.bat :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.agentlab.bex/.layer01_execution.MainActivity
```
或者直接运行：

```cmd
gradlew.bat :app:assembleDebug && adb install -r app\build\outputs\apk\debug\app-debug.apk && adb shell am start -n com.agentlab.bex/.layer01_execution.MainActivity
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
│     ├─ java/com/agentlab/bex/      Kotlin 源码，按下方七层分包
│     │  ├─ layer01_execution/       应用入口和各层之间的明确调度
│     │  ├─ layer02_ui/chat/         对话界面
│     │  ├─ layer03_androidapi/      Android 系统 API 封装
│     │  ├─ layer04_agent/           Agent 调度
│     │  ├─ layer05_common/          公共数据类型和方法
│     │  └─ layer07_storage/         SQLite 数据存取
│     ├─ language/                   界面文案唯一源目录
│     │  ├─ cn.xml                    简体中文
│     │  └─ en.xml                    英文
│     └─ res/                        颜色、尺寸、图片等 Android 资源
│        ├─ drawable/                启动图标的矢量前景
│        ├─ mipmap-anydpi-v26/        Android 自适应启动图标
│        ├─ values/                  统一尺寸、字体、颜色规格
│        └─ values-night/            深色主题颜色
├─ assets/branding/                  BEX 图标矢量原稿
├─ assets/architecture/              README 使用的架构图矢量原稿
├─ gradle/wrapper/                   Gradle Wrapper 版本配置和启动程序
├─ .gradle/、.kotlin/                构建工具生成的缓存，不手动编辑
├─ app/build/、build/                构建输出和中间文件，不手动编辑
├─ settings.gradle.kts               项目名称、模块清单和仓库地址
├─ build.gradle.kts                  根项目使用的构建插件版本
├─ gradle.properties                 Gradle 全局构建选项
├─ gradle/libs.versions.toml         第三方依赖版本目录，目前尚未配置依赖
├─ gradlew.bat、gradlew              Windows 和类 Unix 系统的 Wrapper 启动脚本
├─ check-environment.bat             Windows 编译环境检查脚本
├─ build-install-run.bat             一键构建 Debug、ADB 安装并启动 BEX
├─ README.md                         项目说明和开发指南
├─ .gitignore                        Git 忽略规则
└─ .gitattributes                    Git 文件格式规则
```

### 常见文件的作用

- `layer01_execution/BexApplication.kt`：进程级组装入口，创建各层共享的执行运行时。
- `layer01_execution/MainActivity.kt`：UI 入口；订阅执行状态并把用户操作转为命令。
- `layer01_execution/ExecutionRuntime.kt`：统一接收命令、推进任务状态、调度 Agent 和存储，并发布状态快照。
- `layer01_execution/ExecutionCommand.kt`：定义其他入口提交给执行层的明确命令和来源。
- `layer02_ui/chat/ChatScreen.kt`：显示对话和任务状态；不直接访问 Agent 或 SQLite。
- `layer04_agent/AgentScheduler.kt`：决定如何处理一条用户消息；当前用本地规则演示，尚未连接 AI 模型。
- `layer03_androidapi/DeviceInfoApi.kt`：封装 Android 设备信息 API，当前供 Agent 调度层演示调用。
- `layer07_storage/ChatStorage.kt`：使用 SQLite 保存聊天记录和任务来源、状态、时间及失败摘要；数据库版本升级会保留已有聊天记录。
- `layer05_common/model/ChatModels.kt`、`layer05_common/methods/ChatInputRules.kt`：多个层共用的数据类型、执行来源、任务状态和输入处理方法。
- `AndroidManifest.xml`：声明应用组件、桌面名称、图标和所需权限。新增 Android 组件或权限时通常要检查这里。
- `app/build.gradle.kts`：设置 `applicationId`（安装到手机上的应用标识）、`namespace`（代码和资源使用的命名空间）、最低系统版本及编译版本。
- `settings.gradle.kts`：告诉 Gradle 项目由哪些模块组成；目前只有 `app`。
- 根目录 `build.gradle.kts`：固定 Android Gradle Plugin 版本；模块自己的构建细节放在 `app/build.gradle.kts`。
- `gradle/wrapper/` 和 `gradlew.bat`：让项目使用仓库固定的 Gradle 版本，不依赖电脑上另装的 Gradle。
- `res/`：Android 编译识别的应用资源。需要显示在应用中的图标、颜色、文字等放在这里。
- `assets/branding/bex-logo.svg`：可编辑的 SVG 矢量原稿；启动器使用的是 `res/` 里的 Android 图标资源。
- `assets/architecture/bex-architecture.svg`：七层架构图，嵌入在本 README 的架构说明中。
- `.git/`：Git 自己维护的版本记录，不要手动修改。`build/` 和缓存目录可由构建重新生成，也不应提交。

## Android 代码风格与目录约定

### 编码原则

1. **执行层是应用命令入口和总线**：负责创建对象、安排调用顺序、连接需要协作的层。UI、Worker、Receiver 等入口都提交明确命令；每次跨层调用都由明确的业务流程发起。
2. **UI 层只负责交互**：显示执行层发布的状态、接收输入并提交命令；不直接读数据库，也不直接操作 Android 系统 API。
3. **Android API 封装层包装系统能力**：集中调用 Android 提供的 API，并通过明确的方法暴露能力。
4. **Agent 调度层与 Android API 层平级**：Agent 决定调用哪项能力，只通过明确传入的接口访问 Android API。
5. **公共方法层只放真正共用的内容**：集中公共数据类型、自定义通用方法和第三方库封装；单个功能独有的逻辑留在所属层。
6. **资源层统一管理用户可见内容**：文字统一维护在 `app/src/main/language/cn.xml` 和 `en.xml`，不得在 `res/values/` 等目录另建文案映射；构建时自动生成 Android 标准语言资源到 `app/build/generated/bexLanguages/res/`。图片、颜色和固定媒体仍放在 `res/` 对应资源目录。
7. **存储层统一访问 SQLite**：表结构和读写代码集中在 storage；其他层通过明确的方法读写，不直接拼 SQL 或持有数据库连接。

通用约定：Activity 不保存长期状态，因为 Android 可能销毁并重建它；网络、文件或耗时任务不能卡住界面；权限拒绝、系统不支持、用户取消和真正错误分别处理，不伪报成功。

这套分层落实关注点分离；Kotlin 命名和文件组织遵循 [Kotlin 编码约定](https://kotlinlang.org/docs/coding-conventions.html)。

### 命名约定

- 包名全部小写，并与磁盘目录对应：`com.agentlab.bex.layer04_agent.tools` 对应 `com/agentlab/bex/layer04_agent/tools/`。
- 类和对象用大驼峰：`MainActivity`、`ToolRegistry`；Kotlin 文件名通常与主要类名一致，例如 `ToolRegistry.kt`。
- 函数、变量和属性用小驼峰：`registerTool()`、`permissionState`。
- 常量用大写字母和下划线：`DEFAULT_TIMEOUT_MS`。
- 名称表达具体用途；避免用 `Utils`、`Manager` 这类看不出职责的泛称。

### 当前源码分层

在 `app/src/main/java/com/agentlab/bex/` 下，当前按指定的职责和顺序分层：

1. `layer01_execution/`：应用进程入口、命令分发和任务状态推进。
2. `layer02_ui/`：对话界面。
3. `layer03_androidapi/`：Android 底层 API 封装。
4. `layer04_agent/`：Agent 调度，与 `layer03_androidapi/` 平级。
5. `layer05_common/`：公共模型、方法和外部库封装。
6. 资源层：`app/src/main/language/` 集中维护中英文文案源文件，`app/src/main/res/` 管理图片、颜色、尺寸和媒体；构建时生成标准 Android 语言资源。这些资源均位于 `java/` 源码目录之外。
7. `layer07_storage/`：SQLite 存储。

目录名前缀 `layer01_` 等用于让 IDE 按顺序排列。它们也是合法的 Kotlin 包名组成部分；应用安装包标识仍为 `com.agentlab.bex`。资源目录名 `res` 由 Android 固定，不能加数字前缀。

## 当前架构思路

BEX 按职责分为七层，并按层级编号命名源码目录，便于在 IDE 中查看。编号代表职责顺序，不代表允许随意跨层调用。

1. **执行层**：应用入口和流程总线。负责组装各层并协调一次任务；它可以访问各层，但每条跨层调用都必须由明确流程发起。
2. **UI 层**：显示状态、收集输入，并把用户动作交给执行层；不直接访问 Agent、Android API 或 SQLite。
3. **Android API 封装层**：集中封装 Android 系统提供的能力，并明确每个接口需要的权限和系统条件。
4. **Agent 调度层**：接收执行层交来的任务，决定是否调用工具。它与 Android API 封装层平级，只能通过显式提供的接口调用能力，不直接任意访问系统资源。
5. **公共方法层**：放多个层共同使用的数据类型、自定义通用方法和第三方库封装；单一功能的代码留在所属层。
6. **资源层**：集中管理界面文字、图片、固定媒体和多语言资源。文案源文件放在 `app/src/main/language/`，构建时转换为 Android 标准资源；其他资源放在 `app/src/main/res/`，不在 Kotlin 源码中散落用户可见文案。
7. **存储层**：统一通过 SQLite 管理聊天记录及后续需要持久化的数据，其他层不直接操作数据库。

![BEX 七层架构图](assets/architecture/bex-architecture.svg)

### 谁推进任务和状态

任务由执行层推进，不由 UI 推进。`BexApplication` 在应用进程启动时创建共享的 `ExecutionRuntime`。UI、后台 Worker、通知操作或其他已授权入口都向它提交明确的命令；它负责串起校验、Agent 调度、Android API 和 SQLite。

UI 是一个输入入口和状态显示器：它发送命令，并观察执行层发布的 `ExecutionSnapshot`。任务状态和聊天记录保存在 SQLite；Activity 关闭或重建后，UI 可以重新读取当前状态。Activity 不持有任务本身，也不直接访问 Agent 或数据库。

当前已接入 UI 入口，其他输入源尚未接线。未来 WorkManager Worker 或通知入口应提交同一种执行命令，不能通过启动 UI 来执行后台任务。`ExecutionRuntime` 目前提供后台命令队列和完成句柄，但进程内队列本身不持久；需要跨进程重启可靠执行时，必须先将工作交给 WorkManager。Android 推荐 WorkManager 执行可延迟、需可靠重试或跨重启的后台任务；仅在确实要求精确时刻触发用户可见功能时才使用精确闹钟。[WorkManager 任务调度](https://developer.android.com/develop/background-work/background-tasks/persistent) · [Android 闹钟](https://developer.android.com/develop/background-work/services/alarms)

当前对话流程：UI 提交 `SubmitAgentMessage` → 执行层创建并推进任务状态 → 保存用户消息 → 调用 Agent 调度层 → 必要时通过 Android API 封装层读取设备信息 → 保存回复和最终状态 → 向 UI 发布快照。普通消息仍只返回本地演示文案，尚未接入 AI 模型。

## AI 连接与会话管理：当前实现现状

本节单独记录本次接入后的实现情况。上文的架构职责、统一命令入口、后台任务调度和状态持久化要求继续作为项目设计约束；既有文件和演示流程说明保留作为阶段记录，不因当前实现尚未覆盖而删除或降低要求。

- 当前 UI 通过进程级 `ExecutionRuntime` 发起操作并观察 `ChatSnapshot`，不直接调用模型或数据库。模型调用路径为执行层 → `AgentGateway` → `AiConnection`。
- Agent 层新增 `protocol/` 统一文本对话协议与 `connections/` 厂商连接目录，注册 DeepSeek 与通用 Chat Completions 连接，Qwen 流式响应在 Agent 内聚合成统一文本回复。服务商名称、独立配置与协议适配解耦；切换配置继续使用同一份规范文本历史，其他原生协议需新增适配器。
- 点击对话页左上角侧边栏图标打开左侧会话栏，可新建、切换和删除会话，底部设置入口用于管理服务商连接、Base URL 和 API Key。
- 输入区底栏从左到右为添加操作、思考强度、模型图标和圆形发送按钮；菜单在输入框上方等宽展开。设置中保存多个独立的服务商连接（名称、Provider、Base URL、API Key），每个连接对应一份模型目录，不固定绑定单个模型。输入区按“连接 → 模型名称”两级选择，确认具体模型后才切换活动连接及模型。思考选项按配置协议与能力状态收敛，不支持时仅允许关闭。文件、文件夹目前仅为未开放的占位入口，不读取或上传内容。
- 当前 SQLite 保存会话及消息；API Key 使用 Android Keystore 与 AES-GCM 加密保存。进程重启后恢复会话，未完成请求由用户重试。
- 当前实现尚未补齐上文设计中的统一命令类型、完整任务状态持久化、Worker 与通知入口、跨进程重启的可靠后台调度。这些仍是待落实的架构要求，不能以当前进程内调用方式替代。

协议范围、扩展方式及限制见 [Agent 文本对话协议](app/src/main/java/com/agentlab/bex/layer04_agent/protocol/README.md)。当前支持文本历史与规范化网页工具调用；多模态尚未接入。工具交换记录与网页证据独立于厂商私有会话对象，切换模型时可继续读取既有证据。

### 文案管理与语言切换

- 唯一文案源文件为 `app/src/main/language/cn.xml` 和 `en.xml`。新增、修改文案必须同步维护两份文件；禁止在 Kotlin 中硬编码界面文案或在 `res/values/` 中另建文字源文件。
- `generateBexLanguages` 在构建时校验两种语言的键名、类型与数组长度，生成 `build/generated/bexLanguages/res/values/strings.xml` 和 `values-en/strings.xml`。生成目录不手动编辑、不提交版本控制。
- 设置页提供“简体中文 / English”切换，选择在本机保存并即时应用于界面；不修改手机系统语言，不翻译或改写已有聊天记录。语言代码 `cn` 在运行时映射为 Android 标准 `zh-CN`。

## 全局界面设计规范

- **保留底层页面与交互上下文**：除非明确跳转到独立的大页面，否则不得因弹窗、确认框、关于信息、长按操作或局部菜单而随意关闭、移除或重建底层页面。局部交互应叠加在当前页面之上；关闭、取消或完成后仍保留底层页面、侧边栏、滚动位置、选中项及未提交的输入，避免用户重复打开或恢复操作。是否关闭底层页面必须由明确的导航意图决定，不能作为打开上层内容时的默认副作用。
- 全局界面统一使用 Jetpack Compose，基于 Compose Foundation、UI 和 Animation 构建项目自己的组件库；不使用 Material 3，也不引入 Material 组件库替代。
- 自定义通用组件集中在 `layer02_ui/components/`，包括主题、文字、面板、按钮、图标、输入框、顶部栏、抽屉、确认弹窗和加载指示器。业务页面复用这些组件，不重复实现基础交互。
- 优先采用 Foundation 的文字、编辑、布局、懒列表及点击能力，保留输入法、文字选择、焦点、无障碍语义和系统返回行为；自定义视觉不能牺牲基本交互。
- 性能设计要求：输入状态由最小范围的组件订阅；列表使用稳定标识和内容类型；动画进度尽量在绘制或图层阶段读取；避免无必要的阴影、涟漪、布局动画和持续动画。不预先断言组件替换带来性能提升，实际效果以设备测量为准。
- **每一个页面都必须遵守页面性能规范**：新建或修改任何页面（包含外观设置、模型编辑、二级/三级设置及弹层）时，都必须同时处理导航生命周期、状态订阅、布局、绘制和持久化；不得只套用过渡动画后就认为已完成优化，也不得把这些要求只用于聊天页或模型页。
  1. **稳定层级与状态**：复用同窗口 `BexPageOverlay`，将草稿、选中项与滚动状态放在稳定宿主中；局部交互不关闭底层页面。复杂表单在父页面入场完成后按需提前准备，并保留可复用实例，避免在首次进入动画中同步创建整张大表单。退出结束后才处理导航层级，快速反向返回同样适用。
  2. **最小订阅与按需布局**：输入状态只能由对应字段或最小组件读取，不让一次输入导致整个页面、列表或资源默认值重复计算。长列表和长表单必须使用带稳定 key/contentType 的按需布局；禁止在普通滚动 Column 中一次创建全部重型编辑器。默认资源、派生目录和可复用计算应按实际依赖缓存；滚动重置不能与进场动画争抢同一时段。
  3. **统一浮层与过渡**：选择器复用 `BexDropdown`/`BexInputMenu`，选项覆盖在独立层，不通过插入表单挤动后续内容；尺寸、圆角、成对贝塞尔曲线及透明度全部沿用资源与通用组件。动画进度在图层/绘制阶段读取，不把逐帧状态扩散到业务页面。
  4. **保留底层、减少绘制**：被完全覆盖的页面通过 `BexRetainedPage` 跳过绘制，保留组合、草稿及列表位置；上层开始退出时立即恢复底层绘制。隐藏页面暂停加载转圈、定时任务和无关输入法避让，并屏蔽焦点和无障碍交互。
  5. **本地数据与异步操作**：持久化数据从执行层状态或本地缓存恢复，不能每次进入都要求联网重测。IO、解析和大批数据处理不得阻塞主线程；请求结果归属当前配置，过期结果不得覆盖新草稿。保存、删除、测试及页面返回都有状态拦截，避免重复提交与动画竞争。
  6. **交付前逐页复核**：开发者必须按以上要求复核进入/返回、输入、滚动、菜单和数据恢复路径，修正源码中已确认的问题，并遵守本项目已有编译与实机授权约定。没有设备采样时，只说明源码调整和已执行检查，不宣称已证明不卡顿或虚构性能提升。

- 主题、颜色、字号和形状统一由组件库管理，支持系统深浅色；用户可见文案仅维护 `language/cn.xml` 和 `language/en.xml`，代码仍通过生成的 Android 资源 ID 引用。
- **统一默认字重**：全项目界面文字仅允许默认常规字重，由 `BexTheme.defaultWeight`（`FontWeight.Normal`）集中管理。标题、正文、菜单、会话列表、按钮、占位文字和输入内容均使用它；禁止组件或页面自行设置 Medium、Bold、数值字重或其他粗细。层次通过现有字号、颜色和间距表达，不用加粗区分。构建前检查会拦截局部字重覆盖。
- **强制使用有限视觉规格**：所有按钮、图标、字号、行高、间距、圆角、边框和固定宽高只能引用 `res/values/dimens.xml` 的已有档位，由 `BexStyle` 和 `BexTheme` 读取。禁止在 Kotlin 页面或组件中写裸 `dp`、`sp` 或另设局部尺寸；动态测量、窗口约束及动画进度计算不属于新增固定规格。新增档位需要开发者明确要求，不能为单个页面随意扩充。构建前的 `verifyUiStyleResources` 会拒绝 UI 源码中的裸 `dp`、`sp` 尺寸字面量。
- **过渡动画统一成对管理**：`dimens.xml` 中 `bex_motion_<场景>_enter_ms` / `exit_ms` 管理页面、抽屉、菜单、欢迎语的进入/退出时长（整数毫秒）；`bex_motion_enter_*` / `exit_*` 分别管理两条三次贝塞尔曲线的控制点（fraction 百分比，不是 dp）。代码只通过 `BexMotion` 选择场景和方向，不自行创建局部时长或曲线。加载旋转周期单独管理；调整视觉尺寸时不得改动这些动画参数。各场景还通过 `bex_motion_<场景>_enter_alpha` / `exit_alpha` 管理透明度目标，位移与透明度共享时长与曲线；抽屉遮罩最大透明度单独配置，侧栏在同一 Activity 窗口内绘制，避免额外窗口的默认动画或瞬时变暗。退出内容保留到动画完成后再移除。
- 全项目非圆形外框只使用 `dimens.xml` 中 `bex_corner_radius` 一个基础圆角半径，通过 `BexShapes` 引用；内层 active/选中/按压背景使用 `BexShapes.active`，按“外框半径减去 `bex_active_inset`”推导内圆角，菜单和列表的外部内缩使用同一 inset，禁止把外框半径直接套给内层高亮；侧栏贴左边保持直角，右上、右下使用统一半径，圆形/胶囊使用统一几何形状，不另设局部圆角。
- 导航与性能复核记录见 [UI 导航复核](docs/ui-navigation-review.md)，包括参考实现、已确认原因、调整和验证边界。
- **稳定导航与层级转场**：聊天舞台和侧栏宿主保持组合与状态，二级页面使用同窗口的 `BexPageOverlay`，禁止使用直接 `if/when` 卸载页面冒充转场。打开设置时直接在侧栏之上显示设置页面，不主动关闭侧栏，返回后侧栏状态保留；切换会话也不关闭侧栏，不以会话 ID 为键重建整个聊天页，按会话分别保留草稿和滚动位置；仅当前层处理返回和无障碍遍历。退出内容必须在过渡真正 idle 后才移除，进入过程中反向关闭同样适用。
- **菜单生命周期**：`BexMenuState` 统一管理显示、关闭和待切换菜单；切换不同菜单时先退出旧菜单，期间保留内容快照，避免选项变动导致高度突变；同一入口再次点击必须切换展开/收起目标，图标与背景从同一状态派生（＋/－、下箭头/上箭头），图标通过 `BexAnimatedMenuIcon` 旋转/淡出连续形变，禁止直接切换图片；图标与菜单共用进出时长和贝塞尔曲线，旋转幅度也从 `dimens.xml` 读取；动画期间允许按最后一次点击意图反向，不积压重复打开请求，忽略已失效的退出回调。已选中项保持幂等，退出期间拦截选项交互。菜单外部关闭由宿主处理，避免 Popup 外部关闭与按钮打开在同一次点击中重复触发。不要在重组副作用里拼接多份菜单可见状态。
- 设置首页分组及顺序固定为：模型（模型管理、启动网页搜索与读取）、通用（外观参数、语言）、关于（源代码）。分组标题独立显示在卡片上方；外观参数页支持修改受限的字体、按钮、图标、基础间距、统一圆角、成对动画时长和贝塞尔控制点，保存后全局生效并持久化到本机，提供恢复默认按钮。资源仍是默认值唯一来源；用户覆盖只能使用公共模型中列出的有限 token，通过 BexAppearance/BexStyle/BexTheme/BexMotion 读取，业务组件不添加局部样式值。源代码由执行层通过 Android API 封装交给外部浏览器，地址为仓库 origin 对应的 [GitHub 项目](https://github.com/1182793425/Android-Agent)，返回应用保留原页面。
- **设置面板顶部统一格式**：所有现有和新增设置面板必须复用 `BexSettingsHeader`，采用“‹ 当前面板标题”（例如“‹ 设置”）的紧凑左对齐布局；箭头与标题共享点击区，仅使用最小间距档位，不能叠加通用按钮内边距与标题外边距。返回入口只显示箭头图标，不显示“返回 / Back”文字；保留本地化无障碍说明，点击行为与系统返回遵循同一导航层级。尺寸、字号和字重沿用统一组件规格。
- 设置界面位于 `layer02_ui/settings/`，首页按“模型→模型管理、通用→外观参数/语言、关于→源代码”组织，分组标题放在选项卡片外，不包入圆角矩形；采用语言、外观参数、模型管理子页；模型管理二级页列出已保存的独立配置并提供添加入口，三级页创建、编辑、删除配置。服务商预设来自 Agent 层，UI 不维护厂商地址；当前预设 DeepSeek、OpenAI、Qwen、OpenRouter，并支持自定义 Provider 标识、HTTPS Base URL 和思考参数协议。自定义接口须兼容 Chat Completions；其他原生协议需新增 Agent 适配器。列表可共存多个独立凭据配置，当前仅一个活动配置。
- 侧栏底部仅保留设置；点击问候语左侧 Emoji/Logo 打开不含模型厂商品牌的应用介绍，保留底层侧栏。输入区使用通用模型图标，不把特定提供方图标固定为所有模型的标识。模型选择菜单第一级展示已保存连接及选中态，第二级展示对应连接的缓存模型名称，并提供返回连接列表的入口；两级共用同一个浮层、宽度、惰性列表与统一进出动画，不包含“管理模型”入口。连接配置统一从侧栏设置进入。
- 侧边栏使用独立 `BexSidebar` 组件，提供品牌、最近会话与固定底部操作插槽。顶部仅保留根据手机当地时间显示的问候语及配套 Emoji（没有 Emoji 时回退为小尺寸软件 Logo），不显示应用名或模型状态，直接接“最近”标题，不展示新对话、定时任务、记忆与技能或浏览器入口；新对话由主对话页右上角“＋”创建；当前会话为空时不重复新建且保留草稿，否则优先复用已有空白会话。Logo/问候语、最近标题与底部设置固定，只有最近会话列表溢出可用高度时允许滚动。点击最近会话切换，长按可确认删除；正在请求的会话不能删除。新消息持久化时间，旧记录没有时间时不显示伪造时间。
- 底栏按钮使用统一触控区、可见尺寸和图标档位；文字按钮采用同高度胶囊，使用统一控件字号。弹出列表统一通过 `BexMenuHeading`、`BexMenuItem` 展示纵向选项、说明、勾选和圆角高亮。
- 输入容器 `BexComposer` 提供编辑器、附件区、左右工具栏与弹出菜单插槽；`BexComposerMenu` 注册菜单内容，业务页面不得复制容器或菜单布局来增加功能。
- 本次由开发者明确要求替换原 Material 3 规范，其余项目原则、架构职责和文档维护约定继续有效。
- 界面布局需考虑全面屏安全边距，以及输入法显示时输入区的避让与滚动。

## AI 协作与测试约定

### 设计哲学与文档维护约定

README 中的项目原则、设计哲学、分层职责和架构约束是代码实现必须遵循的要求。**未经开发者明确要求，不得因为当前代码尚未实现、实现不完整或与文档存在差异，就删除、弱化或改写这些要求以迁就现有代码。**

发现代码与设计不一致时，应保留原有设计说明，在独立的“当前实现现状”或“待实现事项”中记录差异，并按照设计约束推进代码。新增功能说明应与设计要求区分；调整设计本身必须有开发者的明确要求，不能由 AI 自行决定。

### 编译与实机测试

默认由 AI 修改代码和文档。**没有开发者的明确要求，AI 只执行编译，成功即可，不进行后续 USB/ADB 安装、启动、截图或实机测试。 USB 实机测试由开发者自行完成。** 只有开发者明确要求 AI 协助相应动作时，AI 才执行授权范围内的操作；修改完成后应如实说明尚未编译或实机验证。


### 本地配置与模型诊断

- 设置的字体、间距、按钮、圆角及动画覆盖与所有模型配置统一由执行层保存，使用 Android Keystore AES/GCM 加密存放在应用私有 SharedPreferences 中；保存成功后更新 UI，失败保留原值。恢复默认只清除外观覆盖，不影响语言、模型或聊天。旧版单密钥配置加载时迁移为独立模型配置，不删除聊天记录。
- 添加连接页提供自定义连接名称（默认填入服务商名称）、服务商选择、API Key 和测试连接；仅自定义服务商额外显示 Provider 和 Base URL。连接设置中的服务商选择器使用统一 BexDropdown 锚点浮层，复用 BexInputMenu 的尺寸、圆角及成对贝塞尔/透明度动画，不挤动表单；菜单长列表使用 LazyColumn，无搜索行。移除独立拉取、独立检测、手动能力覆盖和协议选项。测试连接内自动拉取模型，按服务商返回顺序选中第一个，再检测生成、思考能力及可用强度；连接名称可自由编辑并本地保存，用来区分同一服务商的多个连接；默认建议为服务商名称，不拼接模型 ID。修改名称不清除已拉取目录或检测结果，不影响连接凭据，也不重新触发测试。测试使用首个模型验证连接；编辑已有连接并重新测试时，仍在目录中的上次选中模型保持不变。API Key 不进入日志、聊天历史或错误正文。
- 统一连接测试由用户在配置页主动触发，会向当前服务商发送小额生成请求，可能产生费用，不写入聊天记录。模型列表元数据、实际思考输出及明确拒绝思考参数的错误可形成能力判断；缺少证据保持未知，不把请求成功当成支持思考。能力来源保留元数据与探测信息。已检测的思考强度随配置加密保存在本机，输入框只展示该配置的检测选项；仅能开启但没有可确认等级时展示“开”，无法关闭时不提供虚假的关闭选项。已拉取的完整模型目录及每个模型的能力、强度、检测时间与显式关闭参数随连接指纹自动加密持久化，连同未保存的新配置测试结果也会缓存。打开编辑页直接恢复目录；已检测模型切换时复用缓存，仅未检测模型自动发起检测。显式点击测试连接用于重新拉取和刷新，旧连接结果不能覆盖不同地址或密钥的新草稿。
- 测试连接、拉取列表和思考检测绑定当前草稿标识；编辑地址、密钥、模型或协议后，旧请求结果不能回写到新草稿。列表只提供服务商返回的候选 ID，不保证每个 ID 都支持文本聊天。
- 当前连接通过 Chat Completions 提供统一文本回复，Qwen 的 SSE 响应在 Agent 内聚合；不宣称兼容原生 Anthropic/Gemini 接口或所有厂商的特有参数。预设协议依据：[OpenAI Chat Completions](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create)、[DeepSeek 思考模式](https://api-docs.deepseek.com/guides/thinking_mode/)、[Qwen 深度思考](https://help.aliyun.com/zh/model-studio/deep-thinking)、[OpenRouter 模型元数据](https://openrouter.ai/docs/api/api-reference/models/list-all-models-and-their-properties)。

- 模型编辑页的测试连接按钮占满内容宽度；保存/删除固定在底部同一行、各占一半，新配置的删除按钮禁用。移除“当前模型/使用此模型”按钮，活动配置统一从聊天输入区切换。
- 三级编辑页采用与其他页面相同的 BexPageOverlay 位移/透明度参数：列表入场完成后再预先组合编辑器，编辑器关闭后保留，切换配置复用同一表单宿主。覆盖完成的底页由 BexRetainedPage 暂停绘制、保留组合和滚动状态，开始返回时恢复绘制；不在进场动画期间重置滚动或同步读写磁盘。下拉菜单独立窗口绘制，仅创建可见列表项。源码复核可以确认这些工作已移出过渡关键路径，不代表已测量所有设备的帧率。

- 外观参数页使用 `SettingsListFrame` 按需创建可见输入项；每项持有独立输入状态，默认资源按配置和屏幕密度缓存，修改草稿不即时广播到全局主题。保存/恢复默认位于固定底栏；页面在设置首页入场结束后提前准备，返回首页后保留草稿及滚动位置，隐藏时不跟随输入法变化。

- **连接与模型分离**：模型管理页实际管理连接，新增/编辑入口明确标为“添加连接/编辑连接”，页面不再提供固定模型绑定选择器。存储中的 `ModelProfile.model` 为兼容已有数据保留，含义仅为此连接上次使用的模型或首次测试的默认值；聊天里可随时选择同一连接的其他模型，不需重复添加连接。连接名称独立于 Provider、模型 ID 和目录缓存，管理列表及输入框一级菜单均显示用户保存的名称；不得根据模型 ID 猜测并改写用户名称。
- 切换模型以连接 ID 与模型 ID 共同定位，并同步更新发送请求使用的连接/模型和思考选项，保留同一份对话上下文。模型列表及已检测能力直接读取本地目录；尚未检测的模型首次选用时由执行层检测并缓存。检测返回只能更新同一连接及同一模型的能力，不得覆盖用户后来切换到的模型。

- 设置“模型”分组在“模型管理”下方提供“启动网页搜索与读取”开关，默认关闭，由执行层保存到本机并在重启后恢复。开关使用统一 `BexToggleRow`、有限视觉规格及 `BexMotion.control`。开启后由 Agent 提供 `web_search` / `web_fetch` 两个注册工具，模型按需调用，关闭后不提供工具也不发起搜索/抓取请求。当前仅接入所选 DeepSeek 官方连接的独立 Search/Fetch API，共用该连接的 API Key；其它连接开启此项时明确提示尚不支持，不静默伪装为已联网。


### 网页搜索与读取实现

- `connections/WebConnection` 独立于聊天模型协议；当前 `DeepSeekWebConnection` 调用 `https://api.deepseek.com/v1/tools/search` 和 `/v1/tools/fetch`，不依赖 Responses 内置 `web_search`，也不限制为 Pro 模型。请求固定发往官方 API，密钥不随重定向或目标网页 URL 传递。
- `tools/WebTools` 提供参数校验和工具名白名单；`AgentGateway` 负责“模型发起调用→执行工具→回送结果→继续生成”循环。每轮最多 6 组工具交换、12 次工具调用；搜索每次最多 5 条结果；同轮完全相同调用复用结果。达到上限后用 `tool_choice=none` 请求最终答复，不无限自动重试。
- HTTP 和数据处理在后台执行，网页 API 响应最多读取 200 万字符；单页正文最多提供 16000 字符，摘要最多每条 2500 字符，并在返回结果中显式标注截取。只限制新取得的外部资料，不静默裁剪用户对话历史；超出模型上下文仍明确报错。
- 同一 DeepSeek 模型继续使用工具时回传规范的调用/结果及 `reasoning_content`，满足思考模式的连续调用要求。最终消息保存有类型的工具交换、网页证据、实际返回来源及必要的推理文本；不保存厂商私有会话对象或 API Key。切换其它模型时以规范文本提供网页证据，不把厂商工具对象原样塞给不兼容的协议。
- 回复下方的“网页来源”列表只展示工具实际返回的链接，可交给系统浏览器打开；浮层复用 BexDropdown，底层页面保留，聊天被覆盖时关闭来源浮层。工具失败或无结果不会伪造成成功来源，提示本轮未获得可用来源。浏览器仅在用户点击链接时打开。
- 搜索与抓取使用 DeepSeek 账户余额，开启开关表示允许后续对话按需调用这些工具；普通连接测试/思考检测不会调用网页接口。本轮代码验证只运行约定脚本，未使用用户 API Key 发起计费验证。
- 官方依据：[搜索与抓取](https://api-docs.deepseek.com/zh-cn/guides/search/)、[工具调用](https://api-docs.deepseek.com/zh-cn/guides/tool_calls/)、[思考模式工具历史要求](https://api-docs.deepseek.com/zh-cn/guides/thinking_mode/)。

- 会话数据库升级至 v2：会话顺序、消息索引与消息正文分开保存，正文按 32768 字符分块，并避开 UTF-16 代理对边界。升级时通过 SQLite substr 分段读取旧版整会话 JSON，再在同一升级事务中写入新结构；保留旧聊天、来源与工具证据，失败回滚，避免网页正文累积后单个数据库字段过大导致读取失败。
