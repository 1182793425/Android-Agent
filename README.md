# BEX

BEX（Boundary Explorer）是一个探索 Android 能力边界、以完成手机任务为主的 Agent 应用，使用 Kotlin 与 Jetpack Compose 开发。

## 项目介绍

第一阶段在普通第三方应用权限内，通过 Android 公开 API 和用户授权能力完成操作，并清楚呈现结果与系统限制。当前不依赖 Root 或无障碍服务；Root 能力属于第二阶段。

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
5. **明确能力边界**：对普通应用无法完成的操作记录系统限制和原因，不尝试绕过。Agent 不得读取其他应用私有数据或任意控制其他应用界面，也不得使用 root 或无障碍服务。命令行能力通过显式注册的 android_shell 在应用自身 UID 下执行，受 Android 应用权限和文件隔离限制。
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

- [Android Developers](https://developer.android.com/)：权限、公开 API、Intent、存储与系统行为。
- [Kotlin 编码约定](https://kotlinlang.org/docs/coding-conventions.html)：命名与文件组织。
- [Gradle User Manual](https://docs.gradle.org/current/userguide/userguide.html)：构建和 Wrapper。

### 项目参考与素材

参考 [Eta](https://github.com/Mangi-11/Eta) 的 Android Agent、对话渲染、工具运行时和导航生命周期，以及 [Mika](https://github.com/wangzan101/mika) 的任务与交互设计。BEX 应用实现独立编写，未引入它们的 UI 框架。Eta 使用 PolyForm Noncommercial 1.0.0，Mika 使用 Apache 2.0。

使用的 Eta 模型 Logo 保留[素材来源及文件清单](assets/licenses/eta-model-logos-NOTICE.md)与[随附许可](assets/licenses/eta-model-logos-LICENSE.txt)。其他素材许可记录在 `assets/licenses/`。

## 构建环境版本要求

### 固定版本与下载来源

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

### 版本锁定与 Gradle Wrapper

- `build.gradle.kts` 固定 AGP，`gradle/wrapper/gradle-wrapper.properties` 固定 Gradle。
- `app/build.gradle.kts` 固定 SDK、Build Tools 与 JVM 编译目标；使用 AGP 内置 Kotlin。
- Wrapper 自动下载仓库指定的 Gradle，无需另外安装。

## 编译

在仓库根目录执行。PowerShell：

```powershell
.\gradlew.bat :app:assembleDebug
```

CMD：

```cmd
gradlew.bat :app:assembleDebug
```

APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。仅检查 Kotlin 编译及 UI 样式时使用：

```powershell
.\gradlew.bat :app:compileDebugKotlin --offline --console=plain
```

离线构建要求依赖已缓存；缺少依赖时先联网完成一次构建。`.gradle/`、`.kotlin/`、`build/` 和 `app/build/` 为生成目录，不手动维护或提交。

### 本地测试：使用 debug 密钥签名 release APK

在项目根目录的 PowerShell 中整体复制执行下面的命令块：先构建当前源码，成功后再使用本机已有的 `%USERPROFILE%\.android\debug.keystore` 签名。构建或签名失败会停止。单独执行 `apksigner sign` 不会编译源码，只会给已有 APK 签名；旧的未签名 APK 会生成旧版本的签名包。

```powershell
& {
  .\gradlew.bat :app:assembleRelease
  if ($LASTEXITCODE -ne 0) { throw "构建失败，停止签名。" }
  & "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" sign `
    --ks "$env:USERPROFILE\.android\debug.keystore" `
    --ks-key-alias androiddebugkey `
    --ks-pass pass:android `
    --key-pass pass:android `
    --out "app\build\outputs\apk\release\app-release-local.apk" `
    "app\build\outputs\apk\release\app-release-unsigned.apk"
  if ($LASTEXITCODE -ne 0) { throw "签名失败，请勿使用旧的输出 APK。" }
}
```

验证签名：

```powershell
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" verify --verbose "app\build\outputs\apk\release\app-release-local.apk"
```

输出为 `app/build/outputs/apk/release/app-release-local.apk`，属于使用 debug 密钥签名的 release 构建，供本地测试使用；正式发布使用独立的 release 密钥。APK、签名附属文件及密钥文件均由 `.gitignore` 忽略。

## Windows USB 在线调试

以下操作由开发者手动执行；AI 执行范围见 [AGENTS.md](AGENTS.md#编译与实机验证)。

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

- [AGP 版本与兼容要求](https://developer.android.com/build/releases/about-agp)
- [AGP 内置 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [SDK 环境变量](https://developer.android.com/tools/variables)
- [Gradle Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html)

## 项目目录结构

```text
.
├─ app/
│  ├─ build.gradle.kts               应用标识、SDK 与构建配置
│  ├─ src/test/                     JVM 回归测试（并发、模型绑定、终态解析、标题及日志脱敏）
│  └─ src/main/
│     ├─ AndroidManifest.xml         组件、入口、图标与权限
│     ├─ java/com/agentlab/bex/
│     │  ├─ layer01_execution/       应用装配、调度与状态发布
│     │  ├─ layer02_ui/              聊天、设置与通用组件
│     │  ├─ layer03_agent/           Agent Loop、对话协议与提示
│     │  ├─ layer04_agent_tools/     能力定义、注册、配置与执行
│     │  ├─ layer05_androidapi/      Android 系统 API 封装
│     │  ├─ layer06_common/          公共模型、解析与网络封装
│     │  └─ layer07_storage/         SQLite 与加密设置
│     ├─ language/                   cn.xml / en.xml 文案唯一源
│     └─ res/                        图片、主题、颜色和尺寸
├─ assets/                           品牌、架构图和素材许可
├─ docs/ui-navigation-review.md      历史导航复核记录
├─ gradle/wrapper/                   Gradle Wrapper 配置
├─ build.gradle.kts                  根构建插件版本
├─ settings.gradle.kts               模块清单和仓库配置
├─ gradle.properties                 Gradle 全局选项
├─ gradlew.bat、gradlew              Wrapper 启动脚本
├─ check-environment.bat             Windows 环境检查
├─ build-install-run.bat             开发者手动构建、安装和启动
├─ AGENTS.md                         AI 开发规范
└─ README.md                         唯一 README，集中维护项目说明
```

`.gradle/`、`.kotlin/`、`build/` 和 `app/build/` 是生成目录，不手动维护或提交；`.git/` 由 Git 管理。

### 主要代码入口

- `layer01_execution/BexApplication.kt` 组装运行时；`MainActivity.kt` 托管 Compose、语言与显示模式；`ExecutionRuntime.kt` 按会话持有独立任务、失败状态和流式 StateFlow，协调设置及持久化。
- `layer02_ui/BexApp.kt` 管理聊天、侧栏和设置层级；`chat/` 拆分输入、时间线、工具状态与 Markdown；`settings/` 管理连接、能力、技能和外观，`WebSearchManagementScreen.kt` 管理搜索来源列表与编辑器。
- `layer03_agent/AgentGateway.kt` 运行工具循环；`connections/` 按协议适配；`prompt/` 集中管理系统提示；`protocol/ReasoningParameters.kt` 校验并编码声明式思考参数。
- `layer04_agent_tools/AgentTool.kt` 定义能力契约；`ToolRegistry.kt` 管理调用生命周期；`CapabilityCatalog.kt` 将配置转换为能力对象。
- `layer07_storage/ExecutionLogStorage.kt` 保存有界诊断日志；`layer07_storage/ChatStorage.kt` 保存会话与标题；`AiSettingsStorage.kt` 保存加密配置。资源和构建配置职责见上表。

## Android 代码风格与目录约定

- 执行层是应用命令入口，UI 只提交操作和观察状态；Android API 由封装层提供，Agent 经工具契约调用能力，存储层统一访问数据库。
- 公共层只放真正共用的数据类型、方法和外部库封装；单项能力的辅助逻辑留在自己的 `src/`，避免泛称工具类堆放业务逻辑。
- 包名小写并与目录一致；类、对象与文件使用表达职责的大驼峰名称，函数和属性用小驼峰，常量用大写下划线；源码注释使用中文。
- Activity 不持有长期任务状态；网络、文件、解析和耗时计算离开主线程。权限拒绝、系统不支持、用户取消与真正错误分别处理，不伪报成功。
- 文案仅维护 `app/src/main/language/cn.xml` 与 `en.xml`，构建时校验键名、类型和数组长度，并生成 Android 资源到 `app/build/generated/bexLanguages/res/`；生成文件不编辑、不提交。

## 当前架构思路

编号表示职责顺序，不代表可以任意跨层调用；语言与视觉资源位于 Java 源码之外。

| 目录 | 职责 |
| --- | --- |
| `layer01_execution/` | 应用组装、按会话隔离任务、取消及状态发布 |
| `layer02_ui/` | 聊天、设置与通用组件 |
| `layer03_agent/` | Agent Loop、对话协议与系统提示 |
| `layer04_agent_tools/` | MCP、函数调用、Skill 的注册、执行与进度管理 |
| `layer04_agent_tools/capabilities/alarm/` | 每个模型闹钟操作独立实现与注册；`src/` 只放闹钟专用辅助逻辑 |
| `layer04_agent_tools/capabilities/calendar/` | 每个模型日历操作独立实现与注册；`src/` 只放日历专用辅助逻辑 |
| `layer01_execution/TaskCoordinator.kt` | 持久任务状态、恢复、取消与迟到结果控制 |
| `layer04_agent_tools/capabilities/documents/`、`documenttree/`、`content/` | 每个文件、授权目录、提取与交付操作独立注册 |
| `layer04_agent_tools/capabilities/tasks/`、`memory/`、`notifications/` | 任务、记忆与通知的独立模型操作，存储经注入契约访问 |
| `layer07_storage/AgentRecordStorage.kt` | 任务、记忆、授权与通知的SQLite事务及Keystore密文 |
| `layer05_androidapi/` | Android 系统能力封装；`AlarmApi` 与 `CalendarApi` 独立实现对应动作契约 |
| `layer06_common/` | 公共模型、Markdown 解析与网络封装 |
| `layer07_storage/` | SQLite 会话与加密设置存储 |

![BEX 七层架构与调用路径](assets/architecture/bex-architecture.svg)

- `BexApplication` 组装协议适配器、工具、存储与进程级 `ExecutionRuntime`。UI 只提交操作和观察状态，不直接访问模型、系统 API 或数据库。
- `AgentGateway` 按对话协议选择适配器，通过 `ToolRegistry` 发现和调用本轮能力；Loop 不判断具体厂商、工具类型或用户配置。
- 工具实现放 `layer04_agent_tools/capabilities/`；Android 系统操作委托 `layer05_androidapi/`。单项能力的辅助逻辑留在其 `src/`，真正共用的模型和封装放公共层。
- 数据库访问集中在存储层，由执行层协调；其他层通过接口调用，不自行持有数据库连接。

会话执行与文件边界：

```mermaid
flowchart LR
  UI[当前会话 UI] --> Runtime[ExecutionRuntime]
  Runtime --> A[会话 A Job / StateFlow]
  Runtime --> B[会话 B Job / StateFlow]
  A --> Gateway[AgentGateway / 协议适配器]
  B --> Gateway
  Gateway --> Registry[每轮独立 ToolRegistry]
  Registry --> Context[ToolContext / conversationId]
  Context --> Shell[CommandLine / 通用 Shell]
  Shell --> Workspace[默认 files/workspaces/会话 ID]
  Runtime --> Title[无工具标题请求]
  Gateway --> Logs[ExecutionLog / 按会话和轮次关联]
  Logs --> LogStorage[ExecutionLogStorage / 最多1000条]
  UI --> Details[ConversationDetails / 对话与日志]
  Registry --> Skill[SkillRepository / 加密设置仓库]
```

### 任务入口与状态职责

任务由执行层推进，Activity 只托管 UI。UI、Worker、通知等入口应提交统一命令；任务来源、状态、时间及失败摘要应持久化，Activity 重建后从执行状态恢复。当前已有 TaskCoordinator + WorkManager 的单次持久任务队列；完整命令体系仍待补齐，进程内聊天运行时本身不等于持久调度。已排队任务可恢复，运行中断的任务标记 INTERRUPTED，不自动重放可能有副作用的操作。可靠后台工作应交给 [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent)，仅确需精确时刻触发用户可见功能时使用[精确闹钟](https://developer.android.com/develop/background-work/services/alarms)。

### 后续待落实的架构要求

这些是设计目标，不作为当前已完成能力展示：

- 建立并验证完整的 Android 能力清单，记录权限、适用版本、系统限制与结果。
- 补齐统一执行命令类型、任务来源与完整任务状态持久化。
- Worker、通知等入口应向同一执行层提交命令，不通过启动 UI 执行后台任务；当前仅接入 UI 入口。
- 持久队列已接 WorkManager，仍需实机验证重启、强停、ROM 省电及授权撤销场景；不能保证精确定时、永久常驻或运行中任务无损续接。
- Root 能力仍按第二阶段目标独立推进，不把应用 UID Shell 当作特权执行。

## AI 连接与会话管理：当前实现现状

### 当前功能

| 功能 | 支持范围 |
| --- | --- |
| 模型连接 | Chat Completions、Responses、Anthropic Messages；按协议适配，支持流式输出 |
| 对话 | 多会话并行、本地历史、Markdown、思考折叠、停止后重试或发送新消息；默认结果优先、简短准确 |
| 工具状态 | 显示当前工具、执行阶段、进度、耗时和结果 |
| 网页搜索 | DeepSeek 搜索与网页读取，独立管理官方/自定义兼容来源，测试搜索后保存，聊天输入区一键启停 |
| 安卓命令行 | 通用应用 UID Shell，默认独立会话 workspace；支持管道、脚本与重定向，具有超时和输出限制，不等同于 ADB 或 Root |
| 文件与内容 | 独立工作区读写、SAF授权目录读写、附件/分享接收、PDF分页文本提取、图片中英文OCR、系统语音输入、只读URI文件分享 |
| 任务与记忆 | 加密持久单次任务、排队恢复、状态/结果查看和取消；明确保存、检索、删除的全局记忆 |
| 批准模式 | 请求批准 / 独立模型审查 / 完全允许，输入区与设置页均可切换；确认面板只说明“这次要做什么”，30 秒无操作自动拒绝，可记住本对话同类操作；系统权限与必要目标选择不跳过 |
| 通知 | 普通通知、实时活动厂商适配、通知监听授权与有限历史查询/移除 |
| 能力管理 | 内建函数启停、HTTPS MCP 服务接入、文本技能管理；内建创建/删除技能工具 |
| 界面设置 | 中文/英文、跟随系统/明亮/暗黑模式、统一外观参数与模型图标 |

MCP 当前不支持 stdio、OAuth 或旧版 SSE 传输；技能当前为文本步骤，不安装脚本包。完整回答才会保存，停止或断流后可重试未完成的一轮，也可保留原问题并追加新消息。

源码与 JVM 测试不能证明实机流畅度；仍需开发者采样长对话、并行工具及页面切换的帧时间与内存。验证命令：`./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`。Android 路径、系统命令行为和 Compose 动画仍需实机验证。

### 开始使用

1. 调试版首次启动会写入内置 DeepSeek 配置：文本连接（`deepseek-chat`，`https://api.deepseek.com`）与网页搜索来源共用同一个内置 API Key，并直接成为当前文本配置与搜索来源，可直接发消息验证。要换成自己的凭据，在“设置 → 模型 → 模型管理”编辑该连接或新增连接；删除内置项后不会在下次启动时自动恢复。
2. 在聊天输入区选择连接和模型，发送任务。
3. 需要网页搜索时，确认“设置 → 能力 → 网页搜索”中选中“DeepSeek 内置”来源，再用输入区的“网页搜索”按钮启停。内置来源预置为可用状态（`tested=true`），不代表已实际连通；首次调用失败会按网页不可用处理，可自行测试或换来源。API 调用可能产生服务商费用。
4. 在“设置 → 能力 → 能力管理”启停工具或添加 MCP 服务；“设置 → 能力 → 技能管理”统一管理手动添加和对话创建的技能。函数调用只能由开发者通过代码添加。批准方式在“设置 → 批准”或输入区“批准模式”中切换，两种入口修改的是当前对话的同一份设置。

内置凭据集中在 `layer06_common/model/BuiltInDeepSeek.kt`，由 `AiSettingsStorage.load()` 在首次读取设置时并入并立即加密落盘，只执行一次。该密钥随安装包分发，等同公开，仅用于调试开发；外发安装包前应改为用户自填或服务端代签，并轮换已泄露的密钥。内置连接与来源的启停、删除、改名与其他连接一致，不额外提权。

网页服务管理沿用连接表单：名称、提供商、API Key、测试与底部保存，地址和超时在高级设置中。当前仅支持 DeepSeek 官方及兼容其独立 `/v1/tools/search`、`/v1/tools/fetch` 接口的自定义 HTTPS 来源，不根据聊天生成模型 ID 推断搜索能力。实际搜索测试成功后才能新增或更改来源；改地址、密钥、超时会使测试失效。测试仅验证搜索，不代表读取接口已实测。旧网页密钥迁移为待测试来源。来源目录和当前选择随现有设置加密保存，启停仍仅由聊天按钮控制。

输入草稿经加密记录仓库约500毫秒节流保存，空白页使用独立new草稿槽，首次发送清理该槽；磁盘失败或直接杀进程仍可能丢失末尾未落盘编辑。每个会话独立持有回复任务、临时输出、错误及停止操作；A 进行时可在 B 发起对话。同会话仍串行执行，停止需等待本轮资源清理后才能再次发送。各轮冻结自己的模型和工具配置。流式检查点最多可能缺失最后约一秒的分片（磁盘阻塞或系统直接终止时可能更多），不承诺逐 token 崩溃安全。SQLite v5 为未完成消息增加可更新标识，完整消息保持增量写入；取消、失败和恢复不会自动重放副作用。会话保存在本机 SQLite，连接凭据通过 Android Keystore 加密保存。能力开关从下一轮对话生效。

### 一轮对话

1. 执行层保存用户消息，冻结本轮模型和能力配置。
2. Agent 注册可用工具并生成系统前置提示，向所选协议发送请求。
3. 接收流式文本；工具参数完整且结束状态通过校验后，才执行工具。
4. 将工具结果回传模型，继续生成，不设置固定工具交换轮数或调用次数上限；由模型正常完成、用户停止或请求失败结束。
5. 完整回答通过校验后保存；流式公开内容约每秒保存一次检查点，停止或断流保留已收到部分并标记中断，支持重试，不自动重试有副作用的调用。

模型适配按协议划分，厂商预设仅提供默认配置。详见[对话协议说明](#对话协议适配)。

启动默认进入内存中的空白草稿页；空白会话不写入 SQLite，也不显示在最近会话中，首次发送才落盘。已有空白记录在下一次保存时清理。消息 UTC 毫秒时间随记录持久保存，聊天与详情按设备当前时区显示时间；聊天时间行使用系统短格式并居中，当天只显示时刻，跨天补日期，两分钟内的连续消息共用上一个时间戳。稳定角色提示与本轮设备时间、时区分别注入；中国大陆网络背景、按需技能引导和连续失败两次停止当前路径属于稳定规则；执行层对同一操作名连续两次结构化失败后停止剩余动作，并用无工具请求汇报障碍，不限制正常成功调用的总轮数。这些规则，不枚举具体功能清单。

输入区保留紧凑的批准模式、添加、联网图标、模型与发送/停止按钮，思考档位收拢到添加菜单。批准菜单显式注册，审查连接只在“帮我批准”模式显示。只有列表贴底时跟随正文增长和键盘引起的视口变化，上翻阅读不强制拉底。

### 执行状态

`ExecutionRuntime.state` 发布低频 `ChatSnapshot`；`liveState` 独立发布流式消息和执行状态，仅由 `ChatTimeline` 订阅，避免 token 和心跳驱动设置页、侧栏与输入区重组。

统一 `AgentTool.invocationDetails(call)` 提供操作详情，由注册表递归遮蔽敏感字段并替换已配置凭据，独立放入显示过程记录，不混入高频工具状态。展开工具可查看模型提交的脱敏操作参数及终态；不显示原始工具输出。

三类工具共用 `ToolExecutionStatus`，记录调用身份、显示名称、阶段、工作量和耗时，不携带原始参数、命令、认证头或工具输出。注册表管理开始、运行、释放资源及各类终态；长调用每秒更新耗时，阶段内进度按 100 毫秒限频，结束后拒绝迟到进度。

未知总量只显示阶段、耗时或真实已处理字符/字节；已知总量才显示百分比。MCP 按请求的 `progressToken` 接收递增远端进度。能力接入和生命周期见[工具层说明](#agent-能力接入)。

### 对话渲染与性能策略

- `ChatScreen` 组装页面，`ChatTimeline` 管理消息列表与过程顺序，`chat/markdown/` 渲染正文，`ToolActivity.kt` 承载无背景的过程入口、工具终态与扫光。AI 正文、过程入口、工具详情和代码直接呈现在页面背景，不使用气泡或整块卡片；用户消息保留气泡。
- Markdown 在公共层解析，由后台串行队列消费最新目标，流式追加仅解析未完成尾块，复用完成块及终态解析会话。`layer06_common/markdown/MarkdownRenderIndex.kt` 在后台生成稳定片段索引，聊天列表按 Markdown 块及有界排版片段惰性组合：长正文每片约 2048 字符，代码每片最多 4096 字符或 64 行，表格每片最多 16 行。切分保留代理对、行内样式和链接；代码首片复制完整代码，表格分片共享横向滚动。已完成片段复用索引，仅视口内内容执行文字排版与测量。历史文档缓存上限为 16 份、约 100 万字符，超大单篇不进入共享缓存。
- 模型分片在构造累计字符串前限频，Messages 的文字、思考与签名用缓冲区聚合；聊天和 MCP 共用分块 SSE 读取器。
- 列表使用同一稳定消息节点承载临时与正式回答，避免终态重建解析与短暂缺行。仅发送新问题时主动定位，回答落盘不跳到消息开头；跟随底部按真实布局溢出像素补偿，用户触摸或鼠标滚动立即暂停，到达底部后恢复。Markdown 修订期间保留上一份解析排版，后台结果到达后替换，不在原文与 Markdown 之间切换；只有活动工具有心跳，历史节点不持续计时。会话删除后释放草稿与滚动缓存。

Markdown 支持常用段落、标题、列表、引用、代码、简单表格及行内格式；不宣称完整 GFM，不执行 HTML、脚本或自动加载远程图片，复杂嵌套和公式不做专门排版。以上为源码策略，没有真机采样时不报告性能改善结论。

### 系统提示

对话发送后立即显示“正在连接...”，请求被服务端接受后进入思考等待，随后显示模型实际公开的思考或正文；未公开推理时不伪造思考内容。思考与工具详情默认收起，不因状态更新自动展开；只有用户点击后才解析和组合详情。收起的历史过程不为内部节点创建组合，仅索引最终正文。不再缓存时间线行来卸载正文解析器；终态解析必须与完整正文匹配，原会话持续接收最终目标，避免保留流式半截内容。代码高亮按正文和主题缓存，解析历史缓存同时限制 128 项与约 100 万字符。会话切换直接恢复对应草稿与滚动位置，不先清空内容再淡入。流式列表以分组边界索引复用历史行，避免每个分片复制整份行数组；过程标题不持有增长中的正文。页面隐藏或查看其他会话时不消费无关高频输出，重新显示时读取最新快照。Markdown 只投递变化目标，后台解析后按显示帧发布；流式正文和历史行不做逐行位移动画，避免与跟随滚动干扰。过程入口按文字与箭头的实际高度排版，不套用工具栏按钮的最小触控高度；行间距由时间线统一提供。进行中的入口文字采用从左到右的扫光，状态原地淡入并轻微位移，右箭头旋转为下箭头。思考、正文与工具节点按 SSE 已提供事件及 Agent Loop 实际调用顺序插入；展开节点查看思考或脱敏操作。完成后默认全部收起为“用时…分钟…秒”，最终答案保留在外。总过程在固定列表项内按高度展开，随内容完整展开并由聊天列表统一滚动，不设置最高高度或嵌套滚动区，不重建正文或对整个列表启动位移动画；展开可回看过程与工具信息，完整交换内容见详情页。只有活动且可交互的状态启动扫光，历史不计时、不启动无限动画。`ConversationTraceNode` 和总耗时随完整消息保存，不保存协议续接；旧记录不推断精确顺序和耗时。回答下方操作槽与正文左对齐，上下间距和未展开的用时入口到正文保持一致，图标按实际宽度排列，左右间距统一使用 sm 档位；复制与后续动作复用同一图标组件。存在本轮网页来源时显示浏览器图标，点击通过统一 BexPageOverlay 导航到独立来源页，只展示去重后的网站标题，点击标题打开网站，不展示 URL 路径，不获取或显示站点图标；返回保留聊天滚动位置；不额外渲染整块来源栏，网页证据继续保存在消息中。

历史详情页的“对话 / 日志”标签各占一半宽度，下方集中显示可点击复制的会话 ID。详情按最新消息在前展示，每条消息内展示对应工具参数/结果与批准结论；主聊天保持正序，重复系统提示去重，技术内容默认折叠；日志仅展示当前会话事件，以时间、轮次、阶段和状态定位调用链，展开查看完整阶段标识与异常位置，不在每条内容重复会话 ID。

`layer03_agent/prompt/AgentPromptBuilder.kt` 的系统前缀只放稳定规则、模型名、日期与时区；精确设备时间以文本追加在本轮最后一条用户消息末尾，且整轮只取一次（同一轮内所有模型请求共用同一个值）。原因是服务端前缀缓存（DeepSeek/OpenAI 的自动 KV 缓存）按严格前缀匹配：前缀里只要出现秒级时间，整段历史就不再命中。同理，上下文投影说明使用不含计数的常量文案，停止提示与格式修正才作为额外系统消息插入。只按任务做必要的有界检查，不假设 Root、ADB、GUI 或浏览器登录状态。问候、闲聊和无需操作的解释请求直接作答，不触发设备检查；历史未完成任务不能自动当作本轮继续执行的授权。

手机 Agent 优先完成任务，默认结果优先、一至三句。界面负责进度，模型说明实际结果；部分完成、失败和未核实项必须明确，用户要求完整内容时不机械截断。前置提示不额外发起独立模型请求。接口把私有工具标记写进正文时，不直接终止整轮：同一响应已经带有结构化调用时，只剥离正文中的标记并按结构化调用继续（记一条 protocol-text 事件）；没有结构化调用才把最多16000字符的脱敏原文片段作为不可信文字反馈给同一协议、同一模型，保留已执行工具结果和本轮图片，最多额外一次格式修正请求（可能计费），不自动重放动作或执行异常标记。修正仍失败则返回明确的未完成说明并保留记录，不把之前动作误报为未执行；网络、取消与其他错误不借此自动重试。

渲染与提示设计参考了本机 Eta 的 `ChatMessageItem`、`StreamingMarkdownState`、`AgentToolActivity` 和 `AgentPromptBuilder`；在 BEX 中独立实现，未复制应用源码或引入其 UI 框架。

### 会话标题、详情与诊断

首条消息发起后，当前模型通过独立无工具请求总结标题（最多等待30秒）；不进入 Agent Loop，不改变主对话历史或模型选择。标题保存到 SQLite（v4 自动迁移），顶部居中显示单行省略标题与详情图标，侧边栏使用同一标题。请求失败不阻断回答，下一次发送可重试生成；该请求可能产生服务商费用。

`chat/ConversationDetails.kt` 提供“对话 / 日志”标签页，分别保存滚动位置。对话页后台拆分显示已保存的消息、当轮系统提示、公开思考和工具参数/结果，并遮蔽当前配置中的密钥。旧记录可能没有系统提示；流式公开正文和规范工具状态定期保存；进程恢复后未完成消息标记为中断，不保存原始协议续接。`chat/ReplyActions.kt` 承载完成回复下方的操作插槽，复制本轮全部公开文本，排除思考和工具输出。未完成的最后一条用户气泡左侧显示红色重发图标，新消息发出后旧入口消失。

MainActivity 通过 `GlobalLogging.initialize` 安装进程级日志并保留系统异常处理链；`ExecutionLog` 关联 conversationId、turnId、模型轮次和工具调用 ID，记录开始、结束、取消、异常类型与代码位置；模型HTTP失败额外记录固定ChatFailure分类和数字状态码，不记录服务错误正文，避免把定位工具成功后的模型请求失败误判为定位失败。`ExecutionLogStorage` 在后台串行保存最近1000条事件，页面同时展示当前会话和全局事件；未捕获异常尽力同步保存。日志不记录认证头、参数、正文或异常原始 message；磁盘故障或进程被系统直接终止时不保证最后事件落盘，也不保证存在重构前的历史日志。

### 数据保存

正式消息以稳定 ID 追加且不可变；保存只写新增正文、删除已移除消息，并更新会话顺序与选择，不再因每次发送或选择模型而重写全部历史。

- SQLite 保存会话、网页证据、规范工具交换及安全的工具终态。消息按 32768 字符分块，避开 UTF-16 代理对边界；数据库 v2 的消息分块与 v3 的会话模型选择迁移在事务中完成。
- 凭据和配置使用 Android Keystore / AES-GCM 加密保存。流式草稿不落库，协议私有续接对象仅在本轮内存使用。
- 显示模式随配置保存，并在同一提交中缓存非敏感的主题枚举，供首次 Compose 绘制前读取；启动读取不解密模型凭据。旧设置缺少模式时默认跟随系统。
- 失败或取消的本轮工具状态保留在内存；完整回答的终态随消息保存，旧消息缺少状态字段时按空列表读取。
- 技能变更与 UI 设置共用设置锁和加密存储。表单保存合并并发新增/删除，避免旧列表覆盖新技能或恢复已删项。
- 文案唯一源为 `app/src/main/language/cn.xml` 与 `en.xml`，构建时校验并生成资源；语言切换不翻译历史或更改系统语言。

### 连接与模型诊断

连接与模型分离：连接保存独立名称、凭据及目录，`ModelProfile.model` 仅记录上次使用或首次测试模型。聊天按连接 ID 与模型 ID 共同定位，不根据模型名改写连接名称。添加菜单可导入文件、授权目录或使用系统语音输入。附件复制到发起会话工作区（单文件最多30MiB）；授权目录按会话绑定SAF URI，不能作为Shell路径使用。分享入口可接收文本及最多10个文件，模型按需通过工具读取或提取内容，不自动把全部文件二进制发送给模型；图片按需经 inspect_workspace_image 单独批准后加入当前视觉请求。

测试由用户主动触发，可能产生小额费用，不写入聊天。完整目录及逐模型生成、思考能力、强度和检测时间按连接指纹加密缓存；缺少证据保持未知，不把请求成功视为支持思考。编辑名称和图标不使测试失效；修改地址、密钥、协议、思考参数格式或适用 API 版本使旧结果失效。异步结果绑定草稿令牌、连接和模型，不能覆盖新草稿或后来切换的模型。已检测模型复用缓存，未检测模型按既有明确能力检测流程探测。

### 会话与配置边界

每个会话独立保存连接 ID、模型 ID 和思考强度，切换会话恢复各自选择，不改写其他会话。模型管理可设置新对话默认模型，修改默认值不影响已有会话；删除所用连接后需手动重新选择，不静默切换。旧会话首次读取时以原全局选择初始化并保存。各会话可并行执行，发送中可切换或新建会话，回复仍绑定发起会话，禁止删除正在执行的会话。进程退出会中断请求，重启后由用户重试。模型切换保留规范历史和顺序，不保证模型能力或上下文窗口相同；超限明确失败，不静默裁剪历史。API Key 不进入日志、聊天或错误正文，应用禁用备份，聊天数据库属于普通应用私有数据。

外观只覆盖公共模型允许的有限 token，默认值仍来自资源；草稿不即时广播全局，保存成功后再发布，失败保留原值。恢复外观默认不影响语言、连接或聊天；旧版单密钥配置迁移为独立连接并保留聊天。

### 对话协议适配

#### 调用路径

UI → ExecutionRuntime → AgentGateway → 按 ConversationProtocol 注册的 AiConnection → API。

适配层按协议划分，厂商只属于连接配置。比如 DeepSeek 与某个自建 OpenAI 兼容服务可以共用 ChatCompletionsConnection，使用不同地址和密钥；同一服务的不同 API 可以保存为使用不同协议的连接。

#### 协议实现

| 配置协议 | 实现类 | 默认生成路径 | 工具交换格式 |
| --- | --- | --- | --- |
| OpenAI Chat Completions | ChatCompletionsConnection | /chat/completions | tool_calls / tool 消息 |
| OpenAI Responses | ResponsesConnection | /responses | function_call / function_call_output |
| Anthropic Messages | MessagesConnection | /messages | tool_use / tool_result 内容块 |

路径追加到用户配置的 API 根地址。通常地址包含 /v1；也接受完整生成端点，ConnectionValidation 统一去除已知生成路径再拼接目标路径。禁止重定向转发凭据。

ProviderPresets 只保存厂商的默认地址、协议和可选思考参数格式，不包含厂商请求实现。AiConnection 的注册键是 protocol，不是 providerId。AgentGateway 的聊天和连接测试均按该键选择实现，不根据模型名称推断协议，也不静默回退协议。

#### 配置与界面

连接编辑页可以选择厂商预设、独立选择对话协议、修改地址、填写密钥和可选测试模型 ID。Chat Completions 可单独选择思考参数扩展格式；Messages 可填写 anthropic-version，默认使用 2023-06-01 与 x-api-key。

模型目录按连接的协议请求。服务未提供模型目录接口时，可手动填写测试模型 ID；此时目录端点明确拒绝不会阻止生成测试。聊天输入区仍以连接和模型共同定位，配置中的 model 表示上次使用或测试模型。

协议、地址、密钥和思考参数格式变更会使旧检测结果失效；目录指纹包含协议及适用 API 版本。旧连接缺少协议字段时保留为 Chat Completions，并迁移对应目录指纹。配置与密钥继续通过 Android Keystore 加密保存。

#### 文件、内容与交付

每个模型操作独立实现和注册，文件工具位于 capabilities/documents/，授权目录工具位于 documenttree/，提取与分享工具位于 content/。DocumentApi 只接受当前会话工作区相对路径，检查规范路径与链接边界；DocumentTreeApi 对每次调用检查当前会话根授权与系统持续URI权限。复制、移动不覆盖既有目标，删除不递归删除目录；这不是对通用Shell的OS沙箱保证。

PDF、OCR、文件外发分别经 PdfTextActions/PdfTextApi、ImageTextActions/ImageTextApi、FileExportActions/FileShareApi 接入，互不包含对方的系统业务。PDF 使用 PdfBox-Android 2.0.27.0，每次最多10页、最多10万输出字符，返回页数及截断标记；扫描PDF不自动当作可提取文本。图片使用 bundled ML Kit Chinese Text Recognition 16.0.1，限制输入像素数；结果可能有误，需要核对关键数字。语音入口委托系统识别服务，识别文本作为附件保存；不支持任意音频文件转写，也不保证离线。分享通过 FileProvider 给选定应用单次只读URI；打开分享面板不代表已经外发。

#### 批准与审查

批准控制位于执行层：工具注册表拦截需要批准的操作，具体日历/闹钟工具保留已校验内容的细粒度确认。确认面板显示在当前会话输入区或目标应用上方的浮层里，只给出操作类别（例如“操作屏幕”“截屏”“创建日程”）与“是否允许？”，不展示参数、坐标或工具原文；按钮为“允许”和“不允许”，不允许按钮显示 30 秒倒计时，无人操作时自动拒绝并结束等待。屏幕类操作统一收敛为“操作屏幕/截屏”，不跟随模型的动作粒度。面板可勾选“本对话内相同操作全部批准”，按操作名记忆，随会话分别保存，可在设置 › 批准中清除；系统权限授予、日历目标选择、MCP 自定义操作与屏幕/Shizuku 授权不参与记忆。同一会话确认串行排队，不同会话互不串用，一次性令牌绑定会话与轮次。取消、自动拒绝或超时都清理请求和提示通知。只读工具显式声明不需要重复批准，未知工具默认需要批准。

每一次批准结论——人工批准、人工拒绝、超时自动拒绝、帮我批准允许/拒绝、已记住的操作自动放行——都随本轮回答写入 `ChatMessage.approvals`，并在对话历史详情的“对话”与“日志”标签中以用户语言显示；结论只保存操作名、结果和时间，不保存工具参数原文。

帮我批准使用独立的无工具、无历史续接模型请求；屏幕任务额外提供当前应用、目标控件的公开标签和任务摘要作为不可信审查依据，不能由页面内容构成授权。默认当前连接，也可在按钮菜单选择其他已有连接。系统提示位于 prompt/ApprovalReviewPrompt.kt；只接受严格的 decision/risk/reason JSON，只有 allow + low 才放行，ask 返回人工，deny 阻止操作。格式错误、网络错误、配置失效转人工；超长参数预览不交给模型自动放行。审查是额外模型请求，可能计费；安全提示词不等于模型具有安全保证。完全允许跳过应用内动作确认，不代替Android权限授权、平台能力限制或必要的日历目标选择。批准模式和审查连接按会话分别保存，沿用Keystore加密设置及并发合并；在会话A选择完全允许不会改变会话B的模式。切换模式从后续操作生效，不替用户解决已经等待的具体目标选择。

定位操作 get_current_location 位于 capabilities/location/GetCurrentLocation.kt，经公共 LocationActions 注入 layer05_androidapi/LocationApi，由 MainActivity 桥接系统权限。只在前台获取单次位置，不申请后台权限，不依赖 Google 服务；返回 WGS84 经纬度、精度、提供器、测量 UTC 时间和数据年龄；校验坐标范围及有限数值，超过两分钟的位置返回LOCATION_STALE。结果显式区分location_acquired与route_verified，定位成功不等于已取得地址、地图路线或公交耗时。系统关闭定位、权限拒绝、没有可用提供器或等待超时均返回结构化错误，不编造位置、不持续追踪。[Android 定位接口依据](https://developer.android.com/reference/androidx/core/location/LocationManagerCompat)。

#### 持久任务、记忆与通知

TaskCoordinator 负责持久状态和取消竞态，BackgroundTaskApi 只负责系统调度，AgentTaskWorker 从执行层恢复任务。任务创建先落盘再调度，启动时恢复 QUEUED；RUNNING 中断后标记 INTERRUPTED，需要核对副作用，不自动重试。后台任务继续使用所属会话的模型配置与批准策略。任务记录保存有界结果预览，完整文字结果按片段保存在所属工作区 tasks/任务ID/ 下，避免列表一次加载大正文。任务记录及预览加密保存，工作区交付文本不额外加密；完成/失败时在通知权限可用的情况下提示；不保证精确时间、云端完成或手机后台永久存活。侧栏“任务与记忆”展示当前会话任务与用户主动保存的全局记忆，可取消任务或删除记忆；记忆不作为永久授权。

普通通知与实时活动使用独立模型入口，共享 NotificationActions 契约。notifications/IslandProvider 仅在Android API层选择厂商；NativeIslandAdapter 请求Android实时活动，HyperOsIslandAdapter 使用焦点通知元数据，缺少协议版本/开放平台App ID时明确失败，不静默改成普通通知。通知请求成功不证明已经上岛或被用户看到。NotificationCaptureService 仅在用户通过系统设置启用后收集有限记录，Keystore加密保存最多100条，忽略秘密可见通知和明显验证码；不保证覆盖所有敏感内容，也不代表完整聊天历史。不支持自动回复消息。

灵动岛抽象与HyperOS协议参考开发者本机 ATA 项目 D:\code3\agent2\app\src\main\java\com\agentlab\ata\layer05_androidapi；该项目工具目录当时仅含占位文件。复用了 DynamicIslandContent、IslandStyle 和 HyperOsFocusProtocol 的实现，业务工具、批准、普通通知和存储独立接入BEX。未复制ATA页面或假通话样式。HyperOS需开发者自己的开放平台配置及匹配签名；原生/ColorOS实时活动能否提升由系统决定，均未实机验证。

#### 屏幕观察、自由操作与经验

浮层原生根容器与ComposeView共享LifecycleOwner及SavedStateRegistryOwner，在挂载到WindowManager前绑定，确保WindowRecomposer从窗口根可取得生命周期。

边框适配与绘制缓存参考 Android 官方 [Rounded corners](https://developer.android.com/develop/ui/views/layout/insets/rounded-corners) 和 [Compose 绘制阶段](https://developer.android.com/develop/ui/compose/performance/phases)。当前仅为源码层优化，尚无实机帧耗时采样，不声明已证明流畅度提升。

侧边栏“屏幕操作”页提供“设置无障碍权限”入口，系统服务名称为“BEX 屏幕操作”，需用户手动授权。屏幕能力入口位于 layer04_agent_tools/capabilities/screen/，各操作独立文件注册，src/ScreenTool 只复用参数、启停和异常边界。layer06_common 的 ScreenActions/ScreenPlatform 分离任务协调与原生实现；layer01_execution/ScreenCoordinator 管理设备租约、会话及轮次归属、暂停恢复与用户核实；layer01_execution/screen/ScreenAuditTrail 与 ScreenExperienceStore 分别负责审计和经验的保存、检索、兼容性与反馈。layer05_androidapi/screen/ 下 ScreenAccessibilityService 负责服务事件，ScreenApi 负责节点、动作和快照校验，先验证包名再遍历内容，ScreenScreenshotApi 独立管理 Android 11+ 截图回调与硬件缓冲，ShizukuInputApi/ScreenInputService 只实现固定坐标输入和返回，不提供任意命令字符串、Shell 或自动后端重放。普通 Shell 仍只经 CommandLine 注册入口执行。

get_device_capabilities分别报告BEX服务的系统启用状态与实际连接状态，accessibility=false仅表示当前服务未连接，不能直接解释为用户未授权；enable_screen_access优先打开BEX服务详情，ROM不支持时退回无障碍列表，开关仍由用户操作。authorize_shizuku提供Shizuku状态与授权入口；begin_screen_task 显式声明目标应用包名集合和不包含输入原文的任务摘要，仅建立任务、不自动打开应用，返回app_opened=false和open_app下一步指引；每轮从BEX开始或自动返回后，先打开目标应用再观察。目标内容不在当前视野时先上下或左右滑动、翻页或展开容器再判断不存在，滑动后重新观察并确认已改变位置；不重复进入已确认过的同一界面，界面长期不变或在两个界面间往返时停止操作并向用户说明卡点。观察到BEX自身窗口返回TASK_APP_NOT_FOREGROUND和目标包范围，不等同于权限拒绝；真实系统授权/安装窗口仍拒绝自动操作。跨应用遇到新的选择器时可经 extend_screen_scope 批准扩展范围，不能悄悄更改任务目标。observe_screen 返回有界节点、快照ID、版本和界面指纹；click_screen_node、long_click_screen_node、set_screen_text、scroll_screen_node、tap_screen、swipe_screen、screen_back 必须引用当前观察。一次动作或轮次收尾后旧观察失效；节点动作按路径重新定位，核对前台应用、窗口、控件标识、边界、状态及非敏感文字，其他区域的广告或倒计时刷新不单独使目标失效；有同一observation截图的坐标动作在注入前重新截图，点击只比较目标邻域，滑动比较沿途采样区域，忽略其他区域动态广告；窗口、边界、密码检查仍保留，目标区域明显变化则返回COORDINATE_TARGET_CHANGED_REOBSERVE。局部像素比较是保守的图像变化检查，不保证控件语义身份；无截图依据时仍要求整屏事件版本未变，动态变化会提示先capture_screen；截图检查窗口切换、边界和密码字段，允许普通内容刷新。注入前快照或目标校验失败返回未执行错误，不误报操作可能已执行。节点树最多扫描4000节点、64层，最多返回300节点，优先保留编辑框、可点击节点与可读文字，避免聊天记录挤掉底部输入框，超限返回截断状态；编辑框正文和密码节点内容不返回。任务只允许授权包名范围，BEX自身、授权与安装确认窗口不能通过这些工具自动操作。

屏幕工具标题和详情区分ACCESSIBILITY_TREE与SCREENSHOT_IMAGE；截图工具展开后显示提交给模型的原始编码图片、原点/尺寸说明和模型实际回复及工具动作，失败明确显示错误，不将图片提交等同于模型已识别成功。复核图片仅在进程内保留，最多8张、总计800万Base64字符，每轮复核只保留最近两张，淘汰或重启后提示不可用；图片与复核正文不写入SQLite、日志或经验。

capture_screen 将图片经 ToolContext 的临时图片通道送入下一次请求，图片不进入 ChatMessage、SQLite、日志或经验；同轮最多保留最近两张，只有新图到达才带上前一张用于对比，不把旧图当作当前操作依据。PNG/JPEG 图片编码分别采用 Chat Completions image_url、Responses input_image、Messages image/base64，不根据模型名称猜测视觉能力；真实请求被拒绝时明确报告图片请求失败，不谎称已经看图。inspect_workspace_image 可对当前工作区图片使用同一路径，原附件仍按工作区文件规则保存。截图要求 Android 11+；受保护窗口、设备和ROM限制会返回错误，未实现旧版本MediaProjection录屏回退。截图编码前裁剪到授权窗口边界，捕获期间窗口切换或边界移动则拒绝该图片；截图使用捕获时刻的画面，不因观察之后的普通内容刷新拒绝截图；至多1280长边，描述包含窗口原点、窗口尺寸与图片尺寸，坐标动作使用换算后的屏幕原始像素。不能保证识别出所有敏感自绘内容或窗口内覆盖内容，用户应按具体任务决定是否允许发图。

操作受理后默认等待350毫秒再读取节点；无可交互节点或临时不可读时以200毫秒间隔重读，额外等待最多1秒，不要求广告、计时器等整屏内容静止，也不把等待等同于页面已经加载完毕。节点缺失、失效只刷新观察，不自动重放点击；树截断、节点连续失败或系统返回accepted=false未受理节点动作时，返回新screen与SCREENSHOT恢复策略并停止节点路径；屏幕能力自动截取新画面，通过注册表临时图片通道附到下一次模型请求，模型依据图片定位tap_screen，不再依赖额外一次capture_screen调用。截图恢复生效后，屏幕能力通过通用契约让注册表临时从本轮工具目录移除节点点击、长按、文本输入和节点滚动，直接调用这些已禁用操作也会被拒绝；视觉点击或滑动受理后才恢复节点工具，避免只靠文字提示仍反复使用旧路径。恢复图片可在对应失败工具详情查看；截图失败保留原节点失败并明确报告，不猜测坐标。注册表只为能力明确声明的未执行错误、每轮每操作提供一次策略恢复机会；Loop不硬编码屏幕能力，其他错误仍遵守两次失败上限，截图/视觉恢复失败不无限尝试。

wait_for_screen 有界等待页面指纹变化或可见文字；actionable=1还要求对应控件已启用可交互，超时不算满足条件；用于广告等待和操作后校验，避免固定睡眠后盲点。等待超时只表示条件未满足，不代表上一提交失败。连续两次等待变化后仍没有可读文字、输入控件或描述的界面，暂停任务并交还用户，不重复已受理动作；有文字的普通静态页面不触发此条件。需要用户接管的明确终态由能力声明、注册表确认后直接返回本地化结果，Loop停止同批剩余动作并保留成对结果，不再为接管文案额外请求模型，避免支付/验证等待后又发生工具协议输出异常；这不表示付款或订单已成功。

动作受理与后置验证分别记录，设置文本会回读校验，并随成功结果返回输入后的新screen快照供下一步使用；若输入已受理但后续观察失败，保留输入结果并要求重新观察，不自动重填。旧快照不能继续点击输入后的搜索或发送按钮；其他动作需要重新观察、条件验证或用户核实。验证码或未知身份验证通过 request_screen_takeover 交给用户处理，不声称具备通用验证码自动通过能力。

一个设备同时只有一个屏幕任务，独立聊天及不占屏幕的工具仍可并行。现有 open_app 也经过设备协调，其他会话不能通过该工具切走任务页面；租约约束BEX注册的屏幕工具和open_app，不是OS级隔离，不阻止用户手动切换或其他应用、通用Shell改变界面；外部变化仍由快照校验处理。任务内通过已连接的无障碍服务请求打开授权应用，仍以实际观察验证，不保证所有ROM都允许后台启动。设备租约绑定会话和模型轮次，DeviceCallIdentity随协程传递，等待锁或IO后仍会重新核对归属；后台任务不能抢用同会话其他轮次的租约。单个屏幕任务最多120个动作、15分钟，观察不消耗动作数；这不是正常工具调用的总轮数上限。对话取消或失败立即停止所属轮次的屏幕任务并释放租约和接管浮层；正常结束进入待确认时停止浮层及示范采集；接管期间屏幕贴着边缘有一圈持续呼吸的光晕（四层由窄到宽、由亮到淡的半透明描边，不画实体边框线），顶部胶囊按当前步骤显示“正在点击/正在截屏”等用户语言，截屏前浮层自动隐藏以免进入模型输入；点击、返回、滑动、输入与打开应用被受理后，统一按“设置 › 屏幕操作 › 操作后等待”的时长延后下一次读取（默认 350 毫秒，可选 0 到 4 秒），截图前同样先等待，避免拿到过渡中的过期节点树；用户接管后的暂停记录在所属模型轮次结束时同样释放设备租约，保留确认/恢复入口但不阻挡新任务及普通应用启动。只有旧轮次已收尾后新任务才可接替，运行中或仍未收尾的租约不能被抢占；状态接口分别返回device_lease_active与screen_task_pending_feedback。旧记录不自动标记成功或生成经验，异步停止写入绑定停止时的轮次快照，不借用后续新任务的归属。所属模型轮次正常结束或取消/失败释放屏幕任务后：答复为空或过长、以及取消/失败场景直接复用已有任务栈返回BEX；答复为不超过 400 字的结论时停在目标应用上方显示结果卡片（标题说明已完成或待确认，正文为模型结论节选），卡片提供“返回 BEX”与“知道了”两个出口，点“知道了”留在当前应用；点“返回 BEX”时按用户主动返回处理，不受任务应用范围限制（已在 BEX 时不重复启动），跳转失败保留卡片供重试；接管时不自动返回，用户已切到授权范围以外的其他应用时不抢占前台。返回请求仍可能受ROM后台启动限制，失败记录screen-return日志，不等于界面已验证返回。停止或进程恢复不自动回放，已经送入系统的动作可能生效；取消可以阻止后续调度，不保证撤销已注入的手势或Binder动作。

ScreenOverlayController 在执行层装配 UI，ScreenOverlayWindow 只挂载视图。外部应用内的批准使用 BEX 组件绘制的无障碍浮层，不通过切回BEX去批准自身点击；BEX在前台时沿用输入区确认。运行时使用透明、不可触摸的全屏边框走马灯提示，覆盖系统栏和刘海区域，键盘弹出不压缩边框；线条采用加粗亮芯与柔光，缓存路径、路径测量和描边样式，仅在绘制阶段读取动画进度，使用短路径段减少动态描边工作；Android 12及以上优先从全屏WindowMetrics的WindowInsets读取四角物理像素半径，局部窗口Insets仅作后备；圆角监听由独立原生外层持有，尺寸或方向变化后刷新，避免ComposeView覆盖监听或系统栏裁剪导致圆角不贴合。旧系统使用BexStyle圆角回退，无法保证旧系统与所有ROM的物理边框完全一致。中心区域不覆盖应用内容；接管和停止沿用任务页与通知入口；无障碍按键过滤可用时长按音量下键停止。服务中断会停止当前屏幕任务。任务页位于侧栏“屏幕操作”，可查看任务、逐步记录、确认结果、恢复以及查看/删除经验。

接管先取消当前模型操作，再由用户操作；点击“继续操作”会明确结束接管并要求重新观察。begin的learn参数只表达模型意愿，实际学习默认关闭，必须用户在任务页开启。示范只记录授权应用内可读的控件标识和动作类型，输入事件合并为字段决策，不记录触摸轨迹、输入正文或录屏；离开范围后的操作会暂停采集并提示。无障碍事件不等于完整的人类意图，无法观察到的动作与没有证据的结果均记为未知，不凭“没变化”构造负样本。

screen-tasks、screen-events:<taskId> 与 screen-experiences 使用现有 Keystore 加密记录仓库。动作意图先落盘，之后执行并记录结果；恢复时运行中记录只标记中断。经验在用户确认且允许本次学习后生成，标题由应用和动作类型构成，不复制输入值或任务原文。来源保留 agent/human/mixed，复用反馈分别统计来源；用户对任务的确认不意味着每一步都是正确样本。find_screen_experience 提供候选，use_screen_experience 只引用与当前应用版本和指纹匹配的已确认记录，仍逐步定位验证；复用后的成功/失败由用户反馈计数，失败降为候选。经验检索每次只解密最近64条、返回最多8条，管理页按32条分页访问全部记录。经验最多保存约14万字符，截断有明确标记且不直接复用，不自我改写系统提示或应用代码。审计是事件记录，不是录像回放；任务记录和经验可分别删除。

无障碍与截图依据 [Android AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)；Shizuku API/provider 使用13.1.5，依据 [官方API与UserService说明](https://github.com/RikkaApps/Shizuku-API)；图片输入依据 [OpenAI图片输入](https://developers.openai.com/api/docs/guides/images-vision) 与 [Anthropic视觉输入](https://platform.claude.com/docs/en/build-with-claude/vision)。目前只做源码与静态检查，尚未编译或实机验证这些新增能力。

#### 应用搜索与启动

`capabilities/appsearch/SearchApps.kt` 与 `capabilities/applaunch/OpenApp.kt` 是两个独立模型工具，分别依赖 `AppSearchActions` / `AppSearchApi` 和 `AppLaunchActions` / `AppLaunchApi`，不混入其他能力。能力管理提供独立开关，沿用单项 pending、加密保存及并发合并，同时服从 Function Call 总开关。

`search_apps` 按应用名或包名匹配当前用户下可见、启用且具有公开桌面入口的应用，返回名称、准确包名和分页信息；按包名去重，每页最多50条，默认20条。Manifest 仅声明 MAIN/LAUNCHER 查询，不请求 QUERY_ALL_PACKAGES；不覆盖全部系统包、其他用户或工作资料，不提供应用商店搜索。名称有歧义时模型应先让用户选择，不猜测包名。`open_app` 仅在本应用前台请求打开指定包的桌面入口，不支持任意私有组件、深链或应用内部操作。返回 LAUNCH_REQUEST_SENT 和 verified=false，不把请求成功当作目标界面已验证；不自动重试。权限、可见性、入口不存在及系统拒绝等异常统一返回脱敏字符串。实现参考 [Android 包可见性声明](https://developer.android.com/training/package-visibility/declaring)，实际启动效果需实机验证。

#### 闹钟与日历

闹钟和日历是两个独立管理分组，每个提供给模型的操作分别拥有文件、工具 ID 和注册对象，统一实现 FunctionCallTool。`capabilities/alarm/` 放 CreateAlarm、GetNextAlarm、ShowAlarms、DismissAlarm、SnoozeAlarm；`capabilities/calendar/` 放 CreateCalendarEvent、ListCalendars、ListCalendarEvents、GetCalendarEvent、UpdateCalendarEvent、DeleteCalendarEvent。各目录的 `src/` 只保存所属能力的调用上下文、校验及日程写入辅助逻辑；不通过混合执行器或 domain 字段分流。公共 `ToolInvocation` 只处理通用参数和一次性确认机制，校验参数后通过执行层发出一次性确认请求，在当前会话输入框位置展示操作意图与关键依据，原始参数折叠在详情内，提供批准/拒绝按钮，30 秒无操作自动拒绝。确认令牌绑定会话与轮次，切换会话相互隔离；等待仍受单次工具 5 分钟时限约束，取消、超时或进程退出后不能恢复旧授权。拒绝会返回 USER_DECLINED，不执行或自动重试。能力管理提供独立开关，服从 Function Call 总开关，沿用加密设置与独立 pending 状态保存。

闹钟支持本地时分、标签及 ISO 星期重复（1 周一至 7 周日），不支持指定日期。应用内确认后通过 `AlarmApi` 发送 EXTRA_SKIP_UI=true 的系统闹钟请求，返回 ALARM_REQUEST_SENT；系统应用可能有不同表现，不能验证保存或实际响铃。日历支持标题、带 UTC 偏移的 ISO8601 起止时间、地点和说明；首次经应用内说明与系统读写权限授权后列出可写日历，用户选择并确认后直接写入 Calendar Provider，不跳转日历编辑页。只有插入成功返回日程 URI 后才报告 saved=true；不保证云端同步或提醒触发。提交开始后取消/超时不能证明未写入，禁止自动重试。

`AlarmActions` / `AlarmApi` 独立负责系统闹钟，`CalendarActions` / `CalendarApi` 独立负责日历权限、账户目录和 Provider 读写；闹钟不依赖日历接口，日历不依赖闹钟接口；日历侧提供账户列表、按时间区间查询日程实例、读取详情及普通日程创建/修改/删除。列表最多返回100条且显式标记截断，查询最多366天；重复日程可展开查询，但暂不修改/删除重复、全天或例外日程。修改只覆盖传入字段，确认时显示当前内容和目标内容；写入条件包含确认前读取的快照，数据已变化则失败并要求重新查询确认，不自动重试。不创建/删除日历账户或同步容器。闹钟侧提供下一次系统闹钟查询、创建、打开系统列表、按标签请求解除及当前响铃稍后提醒。系统不提供通用的完整闹钟读取、按ID修改/删除接口；解除不等于删除记录，打开列表不等于模型已读取，所有系统动作请求均标记未验证。后台、缺少闹钟处理应用、拒绝权限、没有可写日历及提供程序错误均返回脱敏字符串。接口依据 [Android 常用 Intent](https://developer.android.com/guide/components/intents-common) 、[AlarmClock](https://developer.android.com/reference/android/provider/AlarmClock) 与 [Calendar Provider](https://developer.android.com/identity/providers/calendar-provider)，系统实际行为需实机验证。

界面节点遍历与图片编码在后台执行；节点在局部finally回收，暂停/取消通过代次和协程身份拒绝迟到观察。截图的硬件缓冲由单次调用管理，迟到回调也释放资源。人工示范采集有去重、并发及400条决策记录上限，达到上限的经验标记为不完整候选。

#### 工具状态摘要与按需回读

ContextProjection由具体能力显式声明哪些旧数据可以被新状态替换，ToolRegistry只构建本轮请求视图，不改写完整ToolExchange或协议私有续接。屏幕操作只将最新节点树完整发送，过期快照保留引用、应用、版本、指纹与条件结果；read_archived_tool_result可按引用重新读取本轮原文，不跨会话/轮次、不重新执行旧动作。归档回读也只保留最新一次完整正文，重复回读不会覆盖原始归档。图片最多保留两张用于前后比较，不写入此归档。此机制不自动裁剪用户消息、约定或普通历史，不发起额外的摘要模型请求。

命中率高低取决于前缀是否稳定：系统提示、工具定义和历史消息都不应包含每轮变化的内容，需要刷新的设备时间放在最后一条用户消息末尾。缓存命中率固定显示在输入框上方一行并居中，压缩成“本轮 x% · 累计 y%”：前者是正在生成或最近一条回答所含全部模型请求（生成过程中就随每轮请求更新，不等落盘），后者是本对话截至当前的累计值，按服务明确返回的缓存读取输入Token数除以输入Token总数加权计算；本轮不含标题生成。Chat Completions解析prompt_tokens_details.cached_tokens或prompt_cache_hit_tokens，Responses解析input_tokens_details.cached_tokens，Messages解析cache_read_input_tokens，后者分母包含普通输入、缓存读取与缓存写入；SSE用量同样聚合，Messages后续usage与起始usage合并。缺失数据及旧消息显示“未提供”，混合数据标注“部分”，不把缺失当作0%；统计随消息保存，不写进模型正文或提示。字段依据 [OpenAI](https://developers.openai.com/api/docs/guides/prompt-caching)、[DeepSeek](https://api-docs.deepseek.com/guides/kv_cache/) 与 [Claude](https://platform.claude.com/docs/en/build-with-claude/prompt-caching) 官方说明。

ChatMessage.contextReplacements保存实际替换数量，聊天与详情显示摘要标记，详情仍保留完整执行记录；模型请求中的摘要视图与开发者审计全文明确区分。归档引用不是当前界面依据，实际动作继续检查最新快照和轮次。未知能力默认不参与状态替换。

#### 工具与推理续接

统一使用 ToolCall、ToolResult、ToolExchange 和 WebEvidence。Agent Loop 从工具注册表获取能力，不设置固定执行轮数和调用次数上限，保留单次超时、取消、资源清理及响应大小校验，协议适配器只负责格式转换。

工具注册表使用统一 try/catch 覆盖调用准备、执行和清理。可恢复异常转换为 JSON 字符串回传模型，包含错误类型、脱敏原因及权限不足标记；清理失败同时保留 execution_result，避免误报为未执行。状态通知故障单独记录，不覆盖工具结果。用户取消继续传播，进程终止与虚拟机致命错误无法保证返回字符串。

不会因调用次数强制发送 tool_choice=none。协议正文校验拒绝代码示例之外的 DSML 私有调用标记，流式暂存不完整标记前缀；已有结构化调用时剥离标记而不是判失败，只有调用真的只以文字形式出现时才要求修正。异常显示兼容性提示并记入日志，不保存为成功回答，也不将文本标记解析成可执行工具。正常结构化工具调用仍须通过完整响应校验后执行。

Responses 使用 store=false，当前轮续接完整 output 及加密推理项。Messages 当前轮续接完整 content 块，以保留工具调用和推理签名。AiReply.continuation → 当前轮 ToolExchange.continuation 仅存在于执行内存；最终消息清除此字段，数据库序列化不保存它。切换协议或模型时只重新编码规范文本和已有证据，不注入其他协议私有对象。

预设仅提供初始值，协议、地址、模型 ID 与思考参数独立配置，不按模型名称猜测路由。高级设置可填写开启/关闭思考的 JSON 参数对象（各最多 4096 字符、8 层、16 个顶层键），覆盖预设编码；禁止覆盖消息、模型、工具和流式字段，参数随连接加密保存并参与目录指纹。留空沿用预设，填写 `{}` 表示不发送对应参数。手工模型 ID 与远端目录取并集，选择模型不自动发起付费探测。Chat Completions 的预设思考扩展由 ReasoningDialect 控制。历史统一投影为规范文本、工具台账与工具证据，不再按厂商名决定历史工具回放；台账只列本轮调用过的操作名与失败次数，不复述参数和完整结果，用于让模型在后续追问时知道执行过什么。当前轮 DeepSeek 格式的 reasoning_content 回传属于该协议扩展，不是单独的厂商适配器。三种协议的流式事件由 connections/streaming/ 下的聚合器处理，AiRequest.onProgress 上报当前请求累计文本与思考，AiReply 仍表示通过协议校验的完整结果。

Chat Completions 按 index 聚合 tool_calls，接收 [DONE] 后校验 finish_reason；Responses 展示文本增量，以 response.completed 中的完整 output 保留函数参数与加密推理项；Messages 按内容块聚合文本、思考、签名和工具 JSON，在 message_stop 后校验 stop_reason。未完整结束的响应不会执行工具。

ExecutionRuntime 使用合并通道按约 50 毫秒将快照发布到所属会话的临时输出，不积压 token 事件。正常结束后用同一消息 ID 替换为正式回答并保存；停止、断流或错误保留已收到的公开输出并标记中断，历史检查点可由同 ID 最终消息替换；重新请求排除不完整回答，不自动执行恢复中的工具。传输取消立即关闭 HTTP 连接，不自动降级或重试。流式请求连续90秒没有有效正文、推理或工具块推进时结束，单次模型请求最长5分钟；SSE注释、ping和空增量不延长等待，超时取消协程并关闭实际连接，显示明确超时错误并保留手动重试，不将已收到HTTP响应头等同于模型正在思考。连接建立单独记录HTTP_CONNECTED诊断阶段。

AgentProgress 同时承载本轮阶段和累计 ToolExecutionStatus 列表，Loop 仅转发工具注册表的统一状态，不识别具体能力。执行层以独立 liveState 向聊天时间线发布高频文字和工具状态，不驱动设置页和输入区刷新。网络快照与执行层合并发布解耦，执行层最小间隔约 50 毫秒，后台解析仍合并过时目标；这不是逐字动画，也不保证每帧都会收到服务端增量。工具状态历史保留最近2048项，工具交换正文仍走原有上下文存储；状态展示本轮对应操作的调用序号，序号不冒充失败重试次数。完整回答的安全工具终态通过 ChatMessage.toolExecutions 保存，不进入模型请求或协议续接对象。

系统前置提示统一由 prompt/AgentPromptBuilder 生成，稳定规则与本轮模型、日期/时区分开；要求只按任务做有界检查、根据实际工具结果判断是否成功，不假设本项目没有的 Root/GUI 等能力，也不重复用正文播报界面已有的工具进度。

#### 范围与限制

当前支持文本、多轮历史、自定义工具调用和三种协议的 SSE 流式对话，检测请求可使用非流式响应。Messages 思考参数使用 adaptive，是否支持由当前模型检测结果决定。当前只新增PNG/JPEG临时图片输入，未实现原生音视频、多模态流式输出、原生托管工具、全部厂商扩展或所有思考模式。截断、不完整响应、非法工具调用和空最终响应明确失败，不静默裁剪对话历史。

协议新增时，在 connections/ 中实现 AiConnection 并按唯一 protocol 注册；若只是已支持协议的新服务，添加预设或配置连接即可。

#### 官方依据

- [OpenAI 流式输出](https://developers.openai.com/api/docs/guides/streaming-responses)
- [Anthropic 流式消息](https://platform.claude.com/docs/en/build-with-claude/streaming)

- [OpenAI 函数调用](https://developers.openai.com/api/docs/guides/function-calling)
- [OpenAI 推理与无状态续接](https://developers.openai.com/api/docs/guides/reasoning)
- [Anthropic Messages](https://platform.claude.com/docs/en/api/messages/create)
- [Anthropic API 版本](https://platform.claude.com/docs/en/api/versioning)
- [Anthropic 认证](https://platform.claude.com/docs/en/api/overview)

### Agent 能力接入

三个能力类型接口放 types/，具体能力统一放 capabilities/，辅助实现放各能力内部的 src/。

```text
layer04_agent_tools/
├─ AgentTool.kt                 统一契约、工具描述与调用上下文
├─ ToolRegistry.kt              注册、发现与调用分发
├─ ToolExecutionReporter.kt     单次调用状态、进度限频和终态收口
├─ CapabilityCatalog.kt         用户配置校验与能力对象创建
├─ types/                      能力类型
│  ├─ McpTool.kt
│  ├─ FunctionCallTool.kt
│  └─ SkillTool.kt
└─ capabilities/               能力目录
   ├─ commandline/
   │  └─ CommandLine.kt        通用命令入口及默认 workspace，执行委托给 CommandLineApi
   ├─ skillmanagement/          内建技能创建与删除函数
   │  ├─ SkillManagement.kt
   │  └─ src/                   执行层实现的技能存储接口
   ├─ mcpservice/               远端 MCP 服务
   │  ├─ McpService.kt
   │  └─ src/                   Streamable HTTP 协议适配
   ├─ skill/
   │  └─ Skill.kt               用户文本技能
   └─ websearch/
      ├─ WebSearch.kt           实现 FunctionCallTool 的能力入口
      └─ src/                   厂商适配、参数校验等辅助实现
```

每个能力通过 id 注册，discover(settings) 声明当前配置下可用的操作，execute(call, context) 返回 String。三类接口使用同一套方法，Agent Loop 无需按类型编写分支。

每个具体能力必须实现 `executionDescriptor(call)`，返回公共层的 ToolExecutionDescriptor；分类由三个类型接口的 type 固定。执行过程通过 `context.reportProgress(ToolProgress(...))` 上报真实阶段、已完成工作量、可选总量与单位。工具结果仍以字符串返回模型，状态通过 ToolRegistry 的 onStatus 回调向上层发布，不能直接访问 UI。

```kotlin
override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.OTHER, "工具名称")

override suspend fun execute(call: ToolCall, context: ToolContext): String {
    context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
    // 校验参数，再在实际阶段变化时上报；未知总量时不填写 total。
    context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
    return "执行结果"
}
```

ToolRegistry 统一管理开始、运行、释放、成功、失败、超时、取消和缓存命中。执行中的耗时每秒更新一次，同阶段高频进度最多每 100 毫秒发布一次；终态立即发布且只发布一次。ToolContext 释放后丢弃迟到进度，不上报命令原文、请求参数、认证头或原始工具结果。失败与超时结果不缓存，不能把返回错误 JSON 的调用标为成功。

网页读取上报已读取字符数，Shell 上报已收集输出字节数，两者不知道总量时不显示百分比。MCP tools/call 附带唯一 progressToken，将匹配令牌且递增的 notifications/progress 转成同一个 ToolProgress；未收到远端进度时仍有连接、执行、清理阶段及耗时。完整回答保存安全的工具终态记录；实时心跳不写数据库。

WebSearch 一次提供 web_search 和 web_fetch 两个操作，厂商选择和实现细节留在能力内部。来源证据通过调用上下文记录，不改变 execute 的字符串返回值。

新增能力遵循同样结构：capabilities/能力名/入口类.kt + capabilities/能力名/src/辅助文件。源码注释使用中文。完整规范见 [AGENTS.md](AGENTS.md)。

CommandLine 实现 FunctionCallTool，暴露 android_shell；参数校验放在能力入口，系统进程执行放在 layer05_androidapi/CommandLineApi。每个对话首次调用时创建 `files/workspaces/<conversationId>`，默认工作目录、HOME、TMPDIR 都指向该空间；工作目录允许选其子目录。技能与密钥仍由独立加密设置仓库管理，不在 workspace 下。旧应用目录中的任务文件不自动迁移，删除聊天暂保留 workspace 文件以免误删产物。

根据开发者指定，android_shell 直接把命令交给 `/system/bin/sh -c`，不再维护命令白名单或限制管道、变量展开和脚本。默认工作目录、HOME、TMPDIR 为自己的 workspace；用户指定绝对工作目录时允许使用应用有权访问的其他目录，未指定时提示模型把文件创建修改留在当前空间。仍校验参数、目录存在性、超时及输出上限，禁止缓存写操作。

workspace 是默认工作目录约定，不是系统级沙箱。通用 Shell 与应用共享 UID，技术上可访问应用有权限访问的设置、技能和其他会话文件；加密设置不能防止同 UID 删除。提示约束不等于强制隔离，系统级沙箱和文件管理界面仍未实现。

#### 超时与资源释放

三个类型接口共用以下生命周期方法：

- `timeoutMillis(call)`：设置执行总时限，默认 30 秒；WebSearch 为 60 秒，CommandLine 为命令超时加 1 秒。
- `onTimeout(call, context): String`：本次调用超时后处理，默认返回 TOOL_TIMEOUT JSON 字符串。
- `release(call, context)`：每次真实调用结束后清理附加资源，成功、失败、超时和取消都会执行。
- `cleanupTimeoutMillis`：超时处理和附加清理各自的时限，默认 5 秒。

资源获取后立即用 `context.registerResource { ... }` 登记关闭动作。正常执行可提前关闭返回的句柄，注册表最终还会逆序清理，关闭动作不会重复执行。资源属于本次调用，不存到能力单例中，避免影响其他会话。

阻塞网络请求通过 `context.blockingIo` 执行，并登记连接的关闭动作；取消时实际断开连接。协程不能强制杀死任意阻塞线程，底层实现必须支持关闭和取消。超时或取消之后不再接收迟到结果或网页证据。用户取消继续向上传播，不伪装成工具超时。

缓存命中不触发执行和清理，超时结果与清理失败结果不缓存。释放失败的返回值保留 execution_result，不能自动重试可能已经产生副作用的操作。

能力管理使用 CapabilityConfig 保存三类自定义项，CapabilityCatalog 根据本轮设置生成对象。分类开关与单项开关共同决定发现结果。WebSearch 由配置目录创建并使用独立密钥、可配置时限；MCP 工具目录由用户同步并保存，聊天发现阶段只读本地目录。

#### 网页搜索与读取

网页服务使用独立 `WebSearchConfig`，适配器按 WebSearchSource.protocolId 注册（当前 deepseek_search），直接接收独立服务配置，不借用聊天 ModelProfile，不随聊天模型切换；旧配置迁移已有 DeepSeek 凭据。启停仅由聊天输入区的“网页搜索”按钮控制，缺少密钥或函数调用分类关闭时明确提示不可用，能力管理页仅配置服务。按钮 busy 只锁定自身点击，开关在本机保存并从下一轮生效。

`web_search` / `web_fetch` 使用官方独立接口，不依赖 Responses 原生托管工具。密钥不传给目标网页或重定向地址；每次搜索最多 5 条结果，API 响应最多读取 200 万字符，单页正文最多 16000 字符、每条摘要最多 2500 字符，截取明确标注。只限制新取得的外部资料，不静默裁剪用户历史。仅可安全复用的同轮只读结果允许缓存，失败不缓存。

网页来源仅展示实际工具证据，失败或无结果不伪造来源；链接仅在用户点击后交给系统浏览器，浮层关闭后保留底层页面。搜索与读取可能产生 DeepSeek 费用，普通连接测试和思考检测不调用网页接口。依据：[搜索与抓取](https://api-docs.deepseek.com/zh-cn/guides/search/)、[工具调用](https://api-docs.deepseek.com/zh-cn/guides/tool_calls/)、[思考模式](https://api-docs.deepseek.com/zh-cn/guides/thinking_mode/)。

#### 内建技能管理

函数调用由开发者编写并注册，用户不再通过配置创建 HTTP 函数。SkillManagement 实现 FunctionCallTool，默认发现 create_skill 与 delete_skill，分别受默认开启的 skillCreationEnabled、skillDeletionEnabled 控制，并服从函数调用总开关。

create_skill 接收名称、说明、Markdown 正文及可选调用名，delete_skill 接收 ID、调用名或唯一名称。持久化通过 SkillRepository 回调到 ExecutionRuntime，在设置锁内更新同一份用户技能列表，沿用加密存储。创建重试幂等，删除仅限用户技能；工具不缓存写结果，成功结果明确从下一轮对话生效。

## 全局界面设计规范

本规范适用于所有页面、编辑器和弹层。

### 统一视觉

- 使用 Compose Foundation、UI、Animation 与项目通用组件，不引入 Material 组件库。
- 尺寸、字号、间距、边框与固定宽高只引用 `dimens.xml` 的有限规格，经 `BexStyle` / `BexTheme` 读取；禁止裸 dp/sp、局部字重和为单页随意扩充规格。新增规格须由开发者明确要求。
- 所有文字统一 `BexTheme.defaultWeight`；层次用既有字号、颜色和留白表达。颜色支持深浅色，用户文案集中在 `language/`。
- “设置 → 外观参数 → 显示模式”提供跟随系统、明亮、暗黑，选择即保存并应用；恢复默认同时回到跟随系统。`BexDisplayMode` 只切换应用资源配置，颜色继续来自 `values/bex_colors.xml` 与 `values-night/bex_colors.xml`，不在页面另建调色板或修改系统设置；切换不重建 Activity、丢弃草稿或更改连接。系统栏图标同步明暗，Android 12 以上通过应用级夜间模式同步下次系统启动屏，较旧系统启动窗口仍跟随系统。参见 [Android 深色主题](https://developer.android.com/develop/ui/views/theming/darktheme)。
- 外框使用 `BexShapes` 的统一半径；内层 active 半径由外框半径减去内缩推导，不能另设圆角。圆形、胶囊和贴边形状使用命名入口。
- 动画时长、曲线和透明度经 `BexMotion` 成对管理，不在业务页面创建局部动画参数；退出内容保留到过渡真正 idle，支持中途反向。
- 模型 Logo 保留原色，以居中 Crop 铺满裁剪区域；展示偏好保存稳定 logoKey，不保存资源整数 ID，不影响连接指纹。
- 欢迎语不使用 Emoji，空白对话在文字上方居中显示软件 Logo。启动窗口和加载页均显示居中 Logo，并匹配深浅色背景；启动 Logo 只播放一次轻微缩放，加载完成后淡出，不用空白页或无限动画代替，不额外添加等待时间。

### 表单展示与信息层级

默认仅展示完成任务必需的信息，自动配置项不要求用户重复填写。连接表单为名称、提供商、API Key、测试与底部保存；协议、地址等放默认收起的“高级设置”。自定义服务按需展开必要地址；折叠保留草稿和检测结果。

| 对象 | 规则 | 组件 |
| --- | --- | --- |
| 页面与底栏 | 统一外边距，当前标题与返回箭头共用紧凑点击区 | SettingsListFrame / BexSettingsHeader |
| 标签、控件、说明 | 固定顺序，说明和错误紧跟所属控件 | BexFormField / BexFormLabel / BexFormHint |
| 输入、下拉与折叠入口 | 共用外框、尺寸、内边距和箭头样式 | BexInputSurface / BexExpandableControl |
| 分组 | 标题位于卡片外，与内容文字对齐；不使用菜单标题代替 | SettingsGroup / BexFormLabel |
| 图标行 | 固定图标列，同类文字起点一致 | BexMenuItem / BexModelLogo |
| 操作 | 每页一个主要操作，保存放底部，测试为中性次按钮；新建页不显示删除 | BexButton |

内容左边界由 `formInset = activeInset + md` 管理；卡片内部已有内缩时不重复叠加。标题上下使用 `sectionGap`，字段内部使用 `fieldGap`；可选提示在注册 LazyColumn item 前判断，避免空项造成间距。

控件的按压、展开和忙碌状态按实例隔离。开关 busy 只锁定自身交互，不改变无关按钮和文字颜色；单项配置更新基于锁内最新值，不写回过时整份设置。

### 页面与导航

- 聊天工具栏显式使用 compact 尺寸，不修改全局表单规格。用户消息保留气泡，AI 回答、代码和过程入口直接使用页面背景，不使用气泡或卡片包裹；行内代码只保留文字格式。
- 设置首页依次为模型（模型管理、能力管理）、通用（外观、语言）、关于（源代码）。模型添加按钮固定底部；技能分类通过“管理技能”进入独立列表。
- 设置顶部统一 `BexSettingsHeader`，只显示返回箭头和当前标题，不再拼接“返回”文字按钮。
- 局部菜单、确认或关于信息叠加在当前页面上，不能顺带关闭底层。设置覆盖侧栏，返回保留侧栏；切换会话不关闭侧栏，草稿和滚动位置按会话保存。
- 二级页面复用 `BexPageOverlay`。被完全覆盖的页面以 `BexRetainedPage` 跳过绘制，保留组合和状态；上层开始退出时恢复底层。隐藏页面暂停计时、加载及无关输入法避让，屏蔽焦点和无障碍交互。
- 侧栏顶部问候语、最近标题及底部操作固定，仅会话列表滚动；新对话由聊天页“＋”创建，优先复用空白会话，长按确认删除，正在执行的会话不能删除。
- 菜单共用 `BexMenuState` / `BexInputMenu`：旧层退出后进入新层，保留退出内容快照；同一入口切换展开目标，连续点击以最后意图为准，忽略失效回调。
- 菜单图标和背景派生自同一状态，图标复用 `BexAnimatedMenuIcon` 连续形变。已选项幂等，退出时拦截选择；外部关闭由宿主统一处理，防止同次点击开关竞争。
- 外观只覆盖允许的 token，并提供恢复默认；源代码及网页跳转由执行层通过 Android API 发起，返回不重建应用页面。

### 性能与基本交互

输入、选择、焦点、输入法、无障碍语义和系统返回交给 Foundation，不因自定义视觉牺牲基本交互。

每个新增或修改页面都必须处理以下方面：

1. **稳定状态**：草稿、选中项和滚动位置由稳定宿主持有；复杂编辑页按需准备，不在进场第一帧同步构建大表单或重置列表。
2. **最小订阅**：输入只影响对应字段；流式文本和工具心跳只影响消息区域。长列表使用稳定 key/contentType，不在普通 Column 中一次构建全部重型编辑器。
3. **绘制与动画**：逐帧状态尽量在图层或绘制阶段读取，不叠加无必要的阴影、涟漪和布局动画；历史工具节点不持有持续计时器。
4. **异步与持久化**：IO、解析及大批计算离开主线程；目录和参数从本地缓存恢复，不因重新进页强制联网。结果绑定当前配置或草稿令牌，保存、删除、测试及返回均防止重复提交。
5. **交付复核**：检查进入/返回、输入、滚动、菜单和数据恢复。遵循[验证范围](AGENTS.md#编译与实机验证)，没有设备采样不宣称已证明不卡顿或报告虚构性能提升。

既有导航调整记录见 [UI 导航复核](docs/ui-navigation-review.md)，记录不替代本规范。

### 通用组件与扩展

基于 Compose Foundation、UI 和 Animation，自行管理视觉与交互，不依赖 Material 组件。

- `BexAppLogo.kt`：软件品牌 Logo，与系统启动图使用同源素材；欢迎区和加载页共用品牌尺寸，侧栏复用小规格。启动过渡位于 `startup/BexStartupScreen.kt`，轻微缩放与淡出均使用 BexMotion，退出后卸载，不保留持续动画。

- `BexModelLogo.kt`：模型图片显示、预制 Logo 目录与自动匹配。品牌图片保留原色，以 Crop 铺满圆形裁剪区域；列表使用 BexStyle.icon，当前模型按钮通过 fillContainer 填满原有控件区域。通用图标使用主题色。
- `BexForm.kt`：统一字段标签、下方说明、输入/选择共用外框 BexInputSurface 与高级设置入口；BexField 和 BexDropdown 共用标签→控件→说明顺序。
- `BexTheme.kt`：不可变深浅色主题、字体样式。
- `BexDisplayMode.kt`：根据已保存的显示模式切换应用资源的 night 配置，统一复用两份颜色 XML；与 BexLanguage 嵌套提供资源，不重建页面或覆盖输入草稿。
- `BexControls.kt`：文字、面板、按钮、图标、顶部栏、分隔线及设置输入框。
- `BexOverlays.kt`：侧边抽屉、确认弹窗和加载指示器。
- 聊天专用的状态型输入组合留在 `chat/ChatInput.kt`，使用 Foundation BasicTextField；业务流程仍交给执行层。

#### 使用约束

页面复用上述基础组件。文字仅维护在 `app/src/main/language/cn.xml` 和 `en.xml`，构建后通过 Android 多语言资源 ID 引用；按钮点击区域统一使用 BexStyle.touch/compactTouch，使用 Foundation 点击语义支持焦点、键盘和无障碍。输入、选择、滚动及输入法交互交给 Foundation。确认与关于信息使用 Compose UI Dialog；侧栏与页面转场在同一 Activity 窗口中进行，支持系统返回并隔离底层可访问语义。

输入的文本读取局限于编辑器、占位符和发送按钮。欢迎语、抽屉位移与透明度在 graphicsLayer 阶段读取动画状态；加载指示器在 Canvas 绘制阶段读取动画状态。不为按钮叠加涟漪、阴影或尺寸动画。消息和会话列表使用稳定 key 与 contentType。

这些是控制开销的实现选择，不能视为已经证实性能提升。后续经开发者授权后在设备上测量帧耗时、输入响应、内存等指标，再决定优化方向。

#### 视觉规格与扩展

`res/values/dimens.xml` 是固定尺寸与字体的唯一来源，`BexStyle` 读取尺寸，`BexTheme` 读取字号和行高。颜色在 `values/bex_colors.xml` 与 `values-night/bex_colors.xml`。不得在组件或页面中新增裸 dp/sp，也不能为单项需求添加随意规格。

底栏统一为资源定义的触控区、可见控件高度和图标尺寸。`BexToolButton` 负责圆形和胶囊的共同对齐；`BexMenuItem` 负责纵向列表行、说明、选中标记和高亮。

`BexComposer` 的插槽：`editor`、`accessories`、`leading`、`trailing`、`popup`。例如后续附件预览放入 accessories；增加按钮放入 leading/trailing；注册新的 BexComposerMenu 并用按钮打开其 id，即可增加菜单而不修改容器。菜单行使用 BexMenuItem 的 leading/trailing 插槽扩展图标和辅助内容。

界面语言由执行层保存选择，`BexLanguage` 提供局部语言资源上下文；设置页可即时切换简体中文与英文，不重建页面或修改用户消息。

#### 侧边栏与圆角

`BexDrawer` 负责模态容器、遮罩、位移和统一右侧圆角。宽度比例来自 `res/values/fractions.xml`，最大宽度来自 dimens。`BexSidebar` 固定展示品牌、最近标题和底部 footer，仅最近会话列表在溢出可用高度时允许滚动；顶部不再展示导航入口；业务层通过插槽传入操作和会话数据。`BexSidebarBrand`、`BexSidebarAction`、`BexSidebarRecent` 为可复用子组件。

全项目非圆形控件只引用 `bex_corner_radius`，统一通过 BexShapes 创建形状；不得把间距档位用作圆角半径，也不得新增本地圆角。圆形/胶囊与贴边直角只使用 BexShapes 的命名形状。

#### 成对过渡动画

`BexMotion` 是动画参数唯一入口，参数源仍是 `res/values/dimens.xml`。每个场景包含 `enter_ms` 和 `exit_ms` 一对时长；统一的 enter/exit 曲线各使用 x1、y1、x2、y2 四个 fraction 控制点。百分比 40% 表示无量纲 0.4，不参与屏幕密度或字号缩放。

调用 `val motion = BexMotion.page/drawer/menu/welcome`，在 transitionSpec 中按目标方向调用 `motion.spec(targetState)`。位移与透明度共用同一对参数，支持动画中途反向。加载指示器使用独立的 BexMotion.loading 连续旋转规格。菜单退出后才移除 Popup；侧栏保留组合并移出屏幕，列表状态不因关闭被销毁；页面或生命周期整体销毁时按 Compose 生命周期立即取消动画。

禁止在其他文件调用 tween、spring 或 CubicBezierEasing 创建局部动画规格，构建前统一检查。

透明度也属于成对动画规格：`enter_alpha` / `exit_alpha` 在 dimens 中定义目标值，`motion.alpha(targetState)` 取出目标，仍使用 `motion.spec(targetState)` 插值。抽屉和菜单从透明到不透明，退出反向；欢迎语进入键盘展开状态时变淡，退出恢复。遮罩使用 `bex_motion_scrim_max_alpha`，侧栏与遮罩同窗口绘制，避免系统窗口动画与 Compose 动画叠加。

#### active 与外框的圆角关系

外框使用 BexShapes.panel（唯一基础半径 bex_corner_radius），内层高亮使用 BexShapes.active：半径 = max(外框半径 - bex_active_inset, 0)。bex_active_inset 是现有间距档位的资源别名，不新增随意圆角。菜单、最近会话列表和底栏的背景内缩同步使用该 inset；最近会话的文字内边距补足到既有标题对齐线。通用按钮的选中、按压与悬停统一使用 active 形状；真正的圆形图标按钮仍为圆形。

#### 字重

全局唯一字重入口为 `BexTheme.defaultWeight = FontWeight.Normal`。全部文字档位和编辑器共享它，BexText 也强制使用默认字重；页面与其他组件不得另设粗细，构建检查会拦截。

#### 设置页顶部栏

所有设置首页和子面板复用 `BexSettingsHeader(title, onBack)`，左侧是带无障碍返回说明的箭头图标，右侧紧接当前标题。禁止各设置面板自行拼接“返回”文字按钮与标题；返回回调交给导航层。

#### 导航宿主与动画生命周期

- BexPageOverlay：稳定底层之上的二级页面，同步位移与透明度，退出完成后才移除。聊天输入、设置草稿和各页滚动状态由对应的稳定宿主持有。
- BexDrawer：同窗口且保留组合，尺寸直接由窗口约束计算，不用 onSizeChanged 回写状态来决定首帧位移。隐藏时清理可访问语义并禁止焦点进入；关闭时停止问候语计时任务。
- BexMenuState：仅一个菜单实例，不同菜单之间按“退出完成→进入下一个”切换，同一入口再次点击切换展开/收起，允许反向并取消旧切换意图，不积压重复打开请求；退出使用当前内容快照，不随配置结果改动高度。
- 动画是否还在执行由 currentState、targetState 与 isIdle 一起判断；不能只看两个状态，否则进入途中返回会提前卸载内容。
- BexSettingsHeader 的箭头和标题为同一个紧凑点击区，避免按钮和标题各自的内边距叠加。

导航流程和对照分析见[历史 UI 导航复核](docs/ui-navigation-review.md)。以上实现独立编写，不复制参考项目代码。

设置页在保留的侧栏上方显示，返回只关闭设置；切换最近会话不关闭侧栏。聊天页不以会话 ID 整体重建，编辑状态和滚动状态按会话缓存。输入框菜单的宿主处理外部空白点击，Popup 不再同时触发外部关闭；选择已选中模型/思考档位不保存配置、不关闭菜单，退出动画期间不允许再次点击选项。

输入框菜单按钮使用 BexMenuState.toggle，并以 isRequested(id) 派生图标、背景与无障碍展开状态；添加按钮为 ＋/－，思考档位从添加菜单进入。退出回调携带菜单 id 并检查目标状态，不能关闭已重新展开的菜单。不同菜单只保存一个最新待切换目标。

菜单按钮图标使用 BexAnimatedMenuIcon：ADD 保留横线、竖线旋转并淡出，CHEVRON 使用同一张图标旋转到另一方向。动画状态只在 graphicsLayer 读取，连续点击从当前位置反向，不移除和重建图标。BexMotion.control 复用菜单进出时长/曲线/透明度端点，旋转角度同样集中在 dimens.xml。

设置分组标题必须位于选项卡片外部；标题使用 BexFormLabel，BexMenuHeading 仅用于菜单。首页按模型、批准、能力、通用、数据、关于六组排列，每项带一句说明副标题：模型管理、批准模式、能力管理、网页搜索、技能管理、外观参数、语言、任务与记忆、屏幕操作、版本与源码全部为一级入口，子页面仍是保留滚动与草稿的二级页面。外观页仅展示统一资源参数，源代码入口的外部跳转通过执行层回调完成。

#### 设置选择器与三级编辑器

- `BexDropdown` 是统一的服务商/模型选择器：锚点等宽 Popup，不把选项插入表单流，复用 `BexInputMenu`、`BexMotion.menu` 与 `BexShapes`。长列表通过带稳定 key 的 LazyColumn 按需组合，选中项重复点击不触发选择回调；页面退出关闭浮层。
- `BexPageOverlay(keepComposed = true)` 支持预先组合并保留编辑页，隐藏时屏蔽焦点/无障碍，仍在绘制阶段读取动画进度。`onOpened` 表示进入过渡真正结束；不要在动画第一帧创建大型表单或重置滚动。
- `BexRetainedPage` 只在完全被上层覆盖时跳过底页绘制，保留其组合/列表状态；上层开始退出就恢复绘制，避免返回时空白。
- 模型管理与网页服务管理统一使用 `SettingsListFrame`：顶部选择器、带图标和地址的连接列表、说明与错误提示，底部固定纯文字主按钮；列表间距和内容对齐复用统一框架。
- 设置底部操作通过 `SettingsListFrame.footer` 固定承载；连接保存为底部主按钮；仅编辑已有连接时展示删除，测试为内容区中性次按钮。

选择器等宽约束：`BexDropdown` 自己持有标题、可见外框和浮层锚点；锚点宽度在内容内缩之前读取，浮层复用同一宽度。页面不得再用带内边距的 `SettingsGroup` 等外框包裹选择器，否则外框与菜单会相差两侧内缩宽度。

模型菜单层级：`BexComposerMenu.lazyContent` 提供惰性菜单插槽；连接列表与具体模型列表复用 `BexInputMenu`，通过 `BexMenuState.navigate` 在旧层退出后显示新层，保留统一宽度、圆角、位移和透明度。模型菜单按钮按整个菜单组反映展开状态；二级返回先回到连接列表，不直接关闭输入区域或底层聊天。

BexChoice 可通过 imageResource 提供图片，BexDropdown 在选中值和选项行统一展示。连接使用 logoKey 保存展示偏好，空值表示自动、generic 表示通用图标；不存储构建生成的资源整数 ID，也不将 Logo 选择计入连接指纹。

表单内容左边界统一为 BexStyle.formInset（activeInset + md）。SettingsGroup 的标题与卡片内部文字对齐；卡片内的行保留 md，独立表单开关使用 inPanel=false。分组标题上下使用 sectionGap（lg），字段内部使用 fieldGap（sm）；标题不另加纵向 padding，隐藏提示不注册空列表项。详细规范见[界面设计规范](#全局界面设计规范)。

## AI 协作与测试约定

### 设计哲学与文档维护

README 中的项目原则、阶段目标、分层职责和界面约束是实现要求。未经开发者明确要求，不得因代码未实现或存在差异而删除、弱化要求；差异记录为待实现事项，改变设计须开发者明确要求。

项目只保留根目录一个 README，新增说明归入所属章节，合并重复内容并同步目录、职责表、架构图和引用，不逐次追加冲突条款，不再拆分为模块 README 或独立的项目说明文档。AI 具体开发规范保留在 [AGENTS.md](AGENTS.md)，素材许可和历史验证记录各自保留。

### 编译与实机验证

默认由 AI 修改代码和文档。没有开发者明确要求，只执行代码修改，不允许自己执行编译，不自主做 USB/ADB 安装、启动、截图或实机测试；实机验证由开发者自行完成。纯文档修改检查内容和链接，不必重新构建应用。交付时如实说明执行过的检查和未验证范围。
