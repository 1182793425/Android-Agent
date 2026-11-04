# BEX

BEX（Boundary Explorer）是一个以完成手机任务为主的 Android Agent 应用，使用 Kotlin 与 Jetpack Compose 开发。

当前阶段使用普通应用权限，不依赖 Root 或无障碍服务。可选运行环境按需安装，不随应用预装大型 rootfs 或模型；Root 能力属于后续阶段。详见[项目目标与边界](docs/project-goals.md)。

## 当前功能

| 功能 | 支持范围 |
| --- | --- |
| 模型连接 | Chat Completions、Responses、Anthropic Messages；按协议适配，支持流式输出 |
| 对话 | 多会话、本地历史、Markdown、思考折叠、停止与重试；默认结果优先、简短准确 |
| 工具状态 | 显示当前工具、执行阶段、进度、耗时和结果 |
| 网页搜索 | DeepSeek 搜索与网页读取，独立配置密钥，聊天输入区一键启停 |
| 安卓命令行 | 以应用自身 UID 执行 Shell，具有超时与输出限制，不等同于 ADB 或 Root |
| 能力管理 | 内建函数启停、HTTPS MCP 服务接入、文本技能管理；内建创建/删除技能工具 |
| 界面设置 | 中文/英文、跟随系统/明亮/暗黑模式、统一外观参数与模型图标 |

MCP 当前不支持 stdio、OAuth 或旧版 SSE 传输；技能当前为文本步骤，不安装脚本包。完整回答才会保存，停止或断流后可重试未完成的一轮。

## 开始使用

1. 在“设置 → 模型 → 模型管理”添加连接：填写名称、选择提供商、输入 API Key，测试并保存。协议、地址等选项在“高级设置”中。
2. 在聊天输入区选择连接和模型，发送任务。
3. 需要网页搜索时，先在“能力管理”配置网页服务，再开启输入区的“网页搜索”。API 调用可能产生服务商费用。
4. 在“能力管理”启停工具或添加 MCP 服务；“技能 → 管理技能”统一管理手动添加和对话创建的技能。函数调用只能由开发者通过代码添加。

会话保存在本机 SQLite，连接凭据通过 Android Keystore 加密保存。能力开关从下一轮对话生效。

## 构建

环境：JDK 17、Android SDK API 36、Build Tools 36.0.0；仓库锁定 AGP 9.5.0、Gradle 9.6.0。应用最低支持 Android 8.0（API 26）。

在仓库根目录执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

APK：`app/build/outputs/apk/debug/app-debug.apk`。环境安装、离线编译与 USB 调试见[构建指南](docs/build.md)。

## 源码架构

源码位于 `app/src/main/java/com/agentlab/bex/`，按七层组织：

| 目录 | 职责 |
| --- | --- |
| `layer01_execution/` | 应用组装、任务调度与状态发布 |
| `layer02_ui/` | 聊天、设置与通用组件 |
| `layer03_agent/` | Agent Loop、对话协议与系统提示 |
| `layer04_agent_tools/` | MCP、函数调用、Skill 的注册、执行与进度管理 |
| `layer05_androidapi/` | Android 系统能力封装 |
| `layer06_common/` | 公共模型、Markdown 解析与网络封装 |
| `layer07_storage/` | SQLite 会话与加密设置存储 |

文案源在 `app/src/main/language/`，图片与视觉资源在 `app/src/main/res/`，不占源码层级。

![BEX 七层架构与调用路径](assets/architecture/bex-architecture.svg)

## 开发文档

- [项目目标与边界](docs/project-goals.md)：阶段目标、完成标准与待实现事项。
- [架构与运行流程](docs/architecture.md)：层间职责、执行状态、流式渲染与数据保存。
- [界面设计规范](docs/ui-guidelines.md)：统一组件、表单、导航和性能要求。
- [工具接入说明](app/src/main/java/com/agentlab/bex/layer04_agent_tools/README.md)：三类接口、进度上报、超时与资源释放。
- [对话协议说明](app/src/main/java/com/agentlab/bex/layer03_agent/protocol/README.md)：协议适配、流式事件和工具续接。
- [开发与 AI 协作规范](AGENTS.md)：代码约定、文档维护和验证范围。

## 致谢与素材

参考 [Eta](https://github.com/Mangi-11/Eta) 的 Android Agent、对话渲染和工具运行时设计，以及 [Mika](https://github.com/wangzan101/mika) 的任务与交互设计；BEX 应用实现独立编写，未引入它们的 UI 框架。Eta 使用 PolyForm Noncommercial 1.0.0，Mika 使用 Apache 2.0。

使用的 Eta 模型 Logo 保留[来源说明](assets/licenses/eta-model-logos-NOTICE.md)与[随附许可](assets/licenses/eta-model-logos-LICENSE.txt)。其他素材许可记录在 `assets/licenses/`。
