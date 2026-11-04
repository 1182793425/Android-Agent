# Agent 工具层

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
   │  └─ CommandLine.kt        安卓本机命令行，系统执行委托给 CommandLineApi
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

新增能力遵循同样结构：capabilities/能力名/入口类.kt + capabilities/能力名/src/辅助文件。源码注释使用中文。完整规范见仓库根目录 AGENTS.md。

CommandLine 实现 FunctionCallTool，暴露 android_shell；参数校验放在能力入口，系统进程执行放在 layer05_androidapi/CommandLineApi。此能力可能修改文件，禁止缓存结果。

## 超时与资源释放

三个类型接口共用以下生命周期方法：

- `timeoutMillis(call)`：设置执行总时限，默认 30 秒；WebSearch 为 60 秒，CommandLine 为命令超时加 1 秒。
- `onTimeout(call, context): String`：本次调用超时后处理，默认返回 TOOL_TIMEOUT JSON 字符串。
- `release(call, context)`：每次真实调用结束后清理附加资源，成功、失败、超时和取消都会执行。
- `cleanupTimeoutMillis`：超时处理和附加清理各自的时限，默认 5 秒。

资源获取后立即用 `context.registerResource { ... }` 登记关闭动作。正常执行可提前关闭返回的句柄，注册表最终还会逆序清理，关闭动作不会重复执行。资源属于本次调用，不存到能力单例中，避免影响其他会话。

阻塞网络请求通过 `context.blockingIo` 执行，并登记连接的关闭动作；取消时实际断开连接。协程不能强制杀死任意阻塞线程，底层实现必须支持关闭和取消。超时或取消之后不再接收迟到结果或网页证据。用户取消继续向上传播，不伪装成工具超时。

缓存命中不触发执行和清理，超时结果与清理失败结果不缓存。释放失败的返回值保留 execution_result，不能自动重试可能已经产生副作用的操作。

能力管理使用 CapabilityConfig 保存三类自定义项，CapabilityCatalog 根据本轮设置生成对象。分类开关与单项开关共同决定发现结果。WebSearch 由配置目录创建并使用独立密钥、可配置时限；MCP 工具目录由用户同步并保存，聊天发现阶段只读本地目录。

## 内建技能管理

函数调用由开发者编写并注册，用户不再通过配置创建 HTTP 函数。SkillManagement 实现 FunctionCallTool，默认发现 create_skill 与 delete_skill，分别受默认开启的 skillCreationEnabled、skillDeletionEnabled 控制，并服从函数调用总开关。

create_skill 接收名称、说明、Markdown 正文及可选调用名，delete_skill 接收 ID、调用名或唯一名称。持久化通过 SkillRepository 回调到 ExecutionRuntime，在设置锁内更新同一份用户技能列表，沿用加密存储。创建重试幂等，删除仅限用户技能；工具不缓存写结果，成功结果明确从下一轮对话生效。
