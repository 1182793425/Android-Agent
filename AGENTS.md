# 开发规范

## 文档职责

- 根 README 仅保留项目概览、使用/构建入口、七层架构和文档导航，不逐次追加实现记录。阶段目标放 docs/project-goals.md，构建步骤放 docs/build.md，运行机制放 docs/architecture.md，界面规则放 docs/ui-guidelines.md；工具与协议细节维护各自模块 README。
- 项目目标、设计哲学、分层与界面约束仍是实现要求。不得因为代码未实现或与文档不同就删除、弱化要求以迁就代码；差异记录为待实现事项。精简文档可以归并、迁移重复内容，但必须保留约束并同步引用。改变设计需开发者明确要求。
- 修改目录或分层时同步目录说明、职责表和架构图；新增说明更新所属章节，避免文末追加冲突条款。源码注释使用中文，包名小写并与路径一致，类/文件名表达职责，避免泛称工具类堆放业务逻辑。

## 编译与实机验证

默认由 AI 修改代码和文档。没有开发者明确要求，代码修改只执行编译，成功后不继续 USB/ADB 安装、启动、截图或实机测试；实机验证由开发者自行完成。纯文档修改检查内容及链接，不必重新构建应用。交付时如实说明执行过的检查和未验证范围。

## 前端表单展示

- 聊天输入区的添加、思考、网页搜索、模型与发送按钮统一显式启用 compact，使用 BexStyle.compactControl/compactTouch；文字按钮同步减小水平内边距。不得为缩小聊天工具栏修改全局常规触控或表单尺寸。

- 默认表单只展示完成任务必需的输入。连接添加固定为连接名称、运营提供商、API Key、测试连接和底部保存；图标与默认地址/协议自动确定。协议、地址、测试模型、思考参数、版本及图标覆盖放在默认收起的高级设置中。
- 高级设置状态由当前草稿独立持有，收起不清空输入。选择自定义服务时展开必要地址配置。新建表单不展示禁用的删除按钮，编辑已有项才展示删除。
- BexField 和 BexDropdown 必须共用 BexFormField，顺序为标签→控件→可选说明/错误。说明通过 helper 关联所属字段，不允许随意插在上一项下方或下一项上方。测试结果固定在测试按钮下方且只显示一次。
- 输入框与下拉选择框的可见外框必须复用 BexInputSurface，统一背景、圆角、边框、最小高度及内边距；下拉选择值不复用菜单行作为外框，避免额外内缩和高度差异。
- 下拉选择与“高级设置”等折叠入口统一使用 BexExpandableControl，共享文字基线、箭头、点击语义与外框。不得另套面板和菜单行实现同类入口。
- 分组标题上下均使用 BexStyle.sectionGap（现有 lg 档位）：上方由页面列表提供，下方由 SettingsGroup 提供，标题自身不再叠加纵向 padding。字段内部使用 fieldGap（sm），不要将分组标题与字段标签的间距职责混用。
- LazyColumn 的可选错误、提示、空态必须在 item 注册前判断是否存在；禁止先注册空 item 再在内部判断，避免不可见项仍产生列表间距。
- 字段标签、输入内容和下方说明的内容左边界由 BexStyle.formInset（activeInset + md）统一管理；卡片已有 activeInset 时内部行只补 md。分组标题用 BexFormLabel，BexMenuHeading 只用于菜单。带图标行预留统一图标列，不单独堆 padding 修正对齐。
- 每页仅一个主要操作，连接保存使用底部主按钮，测试使用中性次按钮。长表单使用稳定 key/contentType 的惰性项，折叠区域不一次构建全部编辑器。其余视觉、状态和导航规则见[界面设计规范](docs/ui-guidelines.md)。

## 对话渲染与前置提示

- 用户消息保留气泡，AI 回答直接显示在页面背景上，不套整块卡片或外框。聊天业务拆为 ChatScreen、ChatTimeline、ToolActivity、chat/markdown，避免所有逻辑堆在单文件。
- Markdown 解析放公共层并在后台串行运行，流式追加复用完成块与稳定 offset；待处理目标采用合并通道，终态不重新创建解析会话。历史缓存同时限定数量与字符预算，不在主线程解析正文或表格内容。
- 只有运行中的工具有耗时心跳，历史工具节点不得持有计时器或无限动画。滚动跟随观察真实排版增长，用户阅读旧消息时不能强制拉到底部。所有样式继续使用 BexStyle/BexTheme/BexMotion，不引入 Eta 的 UI 框架或裸尺寸。
- 系统提示集中在 layer03_agent/prompt/，稳定规则与本轮模型、日期/时区分离，不在系统前缀放每秒变化的精确时间戳。只为任务做必要的前置检查，不宣称未实现的 Root/GUI/终端环境能力，不因工具已启用而扩大用户授权；前置提示不增加独立模型请求。
- 手机 Agent 以完成任务为主，默认答复结果优先、一至三句，确需列表时优先不超过三个短条目。不寒暄、重复计划、复述过程或追加客套收尾；成功说明具体结果，部分完成/失败说明未完成项和必要下一步。调用成功不等于最终效果已验证，不能省略关键失败、不确定性、数字单位或来源。用户要求详细内容或完整交付物时按要求展开，不机械截断。
- 参考外部实现时记录真实来源、适用范围和当前限制；没有实机采样只能报告源码优化与编译结果，不能宣称已证明性能提升。
- 显示模式统一用 UiThemeMode（SYSTEM/LIGHT/DARK），颜色只从 values / values-night 现有文件读取，由 BexDisplayMode 覆盖应用资源配置；不得在业务页面另建颜色表。选择立即保存并应用，保留未保存表单和导航状态；系统栏同步明暗，应用级模式不得修改手机系统设置。

## 模型图片

- 模型与服务图标统一由 layer02_ui/components/BexModelLogo.kt 管理。预制素材放在 res/drawable-xxxhdpi，保留素材原色；仅通用占位图标使用主题着色。
- 连接的 logoKey 只保存稳定图标标识，不保存资源整数 ID。空值表示自动匹配，generic 表示通用图标。图标修改不得清空模型目录、失效连接测试、改写连接名称或影响协议路由。
- 模型列表优先匹配模型系列，再回退到连接厂商；聚合服务上的 Claude 等模型应显示对应模型图标。匹配逻辑仅用于展示，未知项保留通用图标。
- Logo 使用 ContentScale.Crop 铺满并按 BexShapes.circle 裁剪。列表沿用 BexStyle.icon，当前模型按钮填满已有控件区域，不在圆形按钮内嵌入小方图，不增加裸 dp/sp。BexChoice 可携带 imageResource，选择器、列表和当前模型显示复用统一组件。
- 复用开发者提供的素材必须同步更新 README 的来源说明，保留来源附带许可；Eta Logo 清单见 assets/licenses/eta-model-logos-NOTICE.md。

## 对话协议适配

- layer03_agent 的对话适配器必须按协议实现与注册，不按厂商实现。当前为 ChatCompletionsConnection、ResponsesConnection、MessagesConnection，统一实现 AiConnection，以 ConversationProtocol 为唯一注册键。
- AgentGateway 依据 ModelProfile.protocol 选择适配器，连接检测与真实对话必须走同一协议。厂商预设只提供默认地址、协议及可选参数格式；不得根据厂商名或模型 ID 猜测或切换协议，不得失败后静默回退其他协议。
- 对话协议与思考参数格式分离。ReasoningDialect 仅表示 Chat Completions 可选扩展参数的编码，不能替代 ConversationProtocol。若只是已有协议的新服务地址，应增加预设或配置连接，不新增厂商对话适配类。
- 添加和编辑连接在高级设置中允许独立选择协议；更改协议、地址、密钥、思考参数格式或 Anthropic API 版本后，旧测试与目录结果失效。模型目录指纹包含协议、思考参数格式及适用的 API 版本。
- Responses 的函数调用与结果使用 function_call/function_call_output；Messages 使用 tool_use/tool_result，system 字段独立编码。三类协议最终都转换为 AiReply 和规范工具交换，Loop 不处理各协议私有字段。
- 同轮 Responses 完整 output（含加密推理项）和 Messages 完整内容块（含推理签名）只通过 continuation 临时续接；最终 ChatMessage 清除这些字段，SQLite 不保存它们。不得将原始续接对象发送给不同协议或模型。
- 旧设置缺少协议时按 Chat Completions 迁移，并迁移已有目录指纹。保存协议不会自动发送 API 请求；真实计费检测仅由用户操作或已有明确的能力检测流程触发。
- 当前支持文本、自定义工具调用及三类协议的 SSE 流式输出，Messages 思考参数采用 adaptive。只声明已实现的范围，不宣称支持全部厂商扩展或原生多模态功能。
- 流式聚合器统一放 connections/streaming/，通过 AiRequest.onProgress 上报当前请求的累计正文和思考；Loop 不解析协议事件。工具调用分片必须收到完整结束状态并通过校验后才执行，断流不能当作成功或触发自动重试。
- 网络线程仅投递临时快照，执行层通过有界合并通道在主线程更新状态；使用稳定消息 ID，并绑定发起会话。临时输出不得混入历史、数据库或后续请求，完整响应校验成功后再落盘；取消/失败清理临时输出并保留用户消息供重试。
- 流式连接必须支持取消时关闭实际 HTTP 连接，并限制 SSE 行、事件及总响应大小。界面复用紧凑发送按钮显示停止操作；自动滚动仅在跟随底部时进行，不能反复拉回正在上翻阅读的用户。

## Agent 能力接入

- 源码注释使用中文，能力按业务功能命名，例如网页搜索使用 WebSearch，避免用 Connection 等模糊名称表示业务能力。
- layer03_agent 负责模型协议与 Agent Loop；layer04_agent_tools 负责能力定义、注册、配置选择、参数校验及执行；layer05_androidapi 封装 Android API；layer06_common 放公共模型、方法和外部库封装。
- 工具层根目录放统一契约 AgentTool 和注册表 ToolRegistry；types/（能力类型）放 McpTool、FunctionCallTool、SkillTool 三个接口；capabilities/（能力目录）集中放具体能力。每个能力目录直接放入口类，适配、校验等辅助实现放该能力的 src/。例如 capabilities/websearch/WebSearch.kt 实现 FunctionCallTool，辅助文件放 capabilities/websearch/src/。
- 所有能力必须实现 McpTool、FunctionCallTool、SkillTool 之一，统一继承 AgentTool。使用 id 注册能力，discover(settings) 返回可用操作的名称、说明与 JSON Schema，execute(call, context) 统一返回 String。一个能力可以暴露多个操作。
- 三个类型接口固定 type，每个具体能力必须实现 executionDescriptor(call)，并在 execute 的真实阶段切换和取得工作量时调用 context.reportProgress。统一状态使用公共层 ToolExecutionStatus/ToolProgress；不向状态写入原始参数、命令、密钥、请求头或工具输出，也不得按耗时模拟百分比。
- ToolRegistry 负责开始、运行、清理及各类终态，长调用每秒更新耗时，阶段内进度最多每 100 毫秒发布一次；超时、取消和资源释放期间也必须正确收口。终态只发布一次，资源释放后丢弃迟到进度；缓存命中有独立状态，失败结果不缓存。
- 高频文字与工具状态通过 ExecutionRuntime.liveState 单独发布，仅聊天时间线订阅；设置页、侧边栏、输入区继续观察低频 state。合并通道传递累计工具状态列表，不能因丢弃中间分片而丢失工具终态。
- 在应用装配入口创建能力对象并注入 AgentGateway，由每轮 ToolRegistry 注册与发现；能力标识和操作名均须唯一。禁用能力 discover 返回空列表，execute 也要校验启用状态，不得发起请求。
- Agent Loop 只通过统一注册表发现与调用，不得硬编码具体能力、厂商、MCP 服务器或 Skill 的配置与执行逻辑。MCP 和 Skill 的具体运行逻辑由各自能力实现负责。
- 具体能力负责校验参数、权限和用户授权，返回模型可读取的字符串；失败使用结构化错误字符串。不得泄露密钥，协程取消必须继续抛出。命令行执行统一通过显式注册的 CommandLine 能力，以应用自身 UID 运行；不得在 Agent Loop 或其他能力中另建绕过注册表的 Shell 执行入口。
- 默认不缓存调用。仅同轮可安全复用的只读操作可以启用 cacheWithinTurn；有副作用的操作不得启用。保留 Loop 的轮数、次数上限与成对调用记录。
- 网页搜索和读取由 WebSearch 暴露，execute 返回 String；来源证据通过 ToolContext.recordWebEvidence 单独记录。普通能力不需要产生网页证据。
- 用户可见文案集中在 app/src/main/language/，沿用现有 UI 组件与持久化方式。详细目录说明见工具层 README.md。

## 能力超时与资源生命周期

- MCP、Function Call、Skill 统一继承 AgentTool 的生命周期方法：`timeoutMillis(call)` 设置单次总时限，`onTimeout(call, context)` 返回超时结果字符串，`release(call, context)` 释放当前调用的附加资源。默认执行时限 30 秒，注册表允许 1–300000 毫秒；网页能力总时限为 60 秒。
- `cleanupTimeoutMillis` 默认 5 秒，允许 1–30000 毫秒，分别限制超时回调和释放回调。回调必须支持协程取消，禁止无限阻塞。协程超时是协作式机制，不得宣称可以强制终止任意第三方阻塞代码。
- ToolRegistry 统一执行超时控制及 finally 清理，正常结束、异常、超时、用户取消都要覆盖。缓存命中不重新执行，不创建调用资源，也不重复调用生命周期回调。超时及清理失败的结果不缓存。
- 网络连接、进程、流及协议句柄获得后立即通过 `context.registerResource` 登记，尽量在局部 finally 中提前关闭登记后返回的句柄。登记资源逆序释放且只执行一次，单项失败不能阻止其他资源释放。
- 阻塞网络请求使用 `context.blockingIo` 并登记可关闭的连接，取消时实际关闭连接，分段处理间调用 `context.ensureActive()`。不能只用 withTimeout 包住不可取消的阻塞 IO。后台结果如果迟到必须丢弃，不得写入会话或来源证据。
- `onTimeout` 在登记资源关闭后调用，仅处理本次工具执行自身超时；用户取消继续传播。`release` 只清理当前调用资源，不得关闭其他调用共用的客户端或全局连接池。确需管理共享资源时另行实现其所有者的生命周期。
- 超时返回 `TOOL_TIMEOUT` JSON 字符串；释放失败或超时返回 `TOOL_RELEASE_FAILED` / `TOOL_RELEASE_TIMEOUT`，同时保留 `execution_result`，避免把已执行操作误报为未执行。不得自动重试有副作用的操作。

## 安卓命令行能力

- `capabilities/commandline/CommandLine.kt` 实现 `FunctionCallTool`，提供 `android_shell`，参数包括命令、绝对工作目录和超时时间，执行结果为 JSON 字符串。
- 系统执行由 `layer05_androidapi/CommandLineApi.kt` 封装，使用 `/system/bin/sh -c`，仅具有应用自身权限，不主动调用 root，不等同于 ADB shell。
- 每次调用是独立非交互会话，默认工作目录为应用文件目录。默认超时 30 秒，最大 120 秒；标准输出和标准错误分别保留最多 64 KiB，超限明确标记且继续排空管道。
- 命令可能产生副作用，禁止缓存执行结果。超时或取消会终止当前 Shell，不保证终止其派生的后台进程，不得宣称具备完整进程组清理能力。
- Shell 保留底层执行超时与输出收集，注册表的总时限为有效命令超时加 1 秒；进程及管道同时登记到 ToolContext，正常结束或取消时幂等关闭。

## 能力管理与用户配置

- 网页搜索的启停入口统一为聊天输入区的“网页搜索”按钮，高亮表示实际启用、灰色表示关闭或不可用。能力管理及网页配置页只保留服务配置，不重复放置启停开关。缺少密钥或 Function Call 分类未开启时明确提示，不显示为已联网。
- 聊天网页按钮使用现有独立开关保存路径与 CapabilitySettingKey.WEB_SEARCH。busy 仅锁定自身点击，不改变颜色或全页控件状态；开关设置保存在本机，更改从下一轮对话生效。

- 能力列表的单项开关使用独立的 pendingCapabilitySettings 标识，不得通过全局 savingSettings 禁用整页。BexToggleRow 的 busy 只锁定当前控件交互，不改变其正常文字与轨道配色。按压状态和动画状态必须由控件实例独立持有。
- 单项开关更新在 settingsLock 内读取最新配置并修改目标字段，不得把点击时捕获的整个旧配置写回。表单保存必须保留排队期间其他开关已经提交的更新，禁止不同设置互相覆盖。

- 设置的“模型”分组提供“能力管理”；页面管理 Function Call、MCP、Skill 分类开关；内建函数只管理启停，MCP/Skill 支持添加、编辑、删除。分类开关关闭时保留单项偏好，不向下一轮对话注册该类能力。
- 网页搜索与读取使用独立的 WebSearchConfig 保存厂商、密钥和时限，当前仅适配 DeepSeek。旧设置首次读取时将已有 DeepSeek 凭据迁移为独立配置；不再根据聊天模型选择网页服务。
- CapabilityCatalog 负责将用户配置转换为三类接口对象，并由应用装配入口注入 AgentGateway。Loop 不判断配置类型。新增适配继续放 capabilities/能力名/，辅助实现放 src/。
- 所有用户配置与认证请求头使用现有 Android Keystore 设置密文保存。界面文案维护在 cn.xml 与 en.xml。列表和表单沿用统一组件、覆盖页和按需组合，不在进场动画中同步读写设置或拉取工具目录。
- MCP 目前接入 HTTPS Streamable HTTP，处理初始化、工具列表分页、JSON/SSE 响应与工具调用；只声明实际支持的客户端能力。不支持本地 stdio、旧版 SSE 传输、OAuth 或服务器主动请求，不得宣称完整支持所有 MCP 服务。
- MCP 工具目录由用户点击同步后拉取，保存后才注册；修改服务地址或请求头必须清除旧目录，异步结果必须绑定草稿令牌。调用使用独立会话，结束时尝试终止服务会话并关闭本地连接；不自动重试有副作用的远端操作。
- Function Call 仅由开发者编写代码实现并注册；用户界面不提供添加、编辑用户 HTTP 函数的入口。旧版 FUNCTION_CALL 配置可以读取但不能注册执行或再次保存。用户仍可管理 MCP 与 Skill 配置。
- 用户 Skill 当前为文本技能，可以填写或粘贴 Markdown 步骤；模型调用后获得正文并结合已启用工具完成任务，不安装脚本包，也不把返回技能正文当作任务执行成功。
- 技能分类仅展示总开关及“管理技能”入口；手动添加与 create_skill 创建的技能共用独立技能管理页和同一持久化列表。单项启停、编辑、删除放在该页，添加按钮固定在底部；总开关关闭时仍允许管理单项偏好。页面及编辑器独立保存导航、草稿和滚动状态，隐藏页面不可交互。

## 内建技能管理函数

- SkillManagement 实现 FunctionCallTool，提供 create_skill 和 delete_skill；两个开关分别保存且默认开启，同时服从函数调用分类总开关。应用入口通过 SkillRepository 注入 ExecutionRuntime 回调，不在工具层直接读写设置文件或数据库。
- 创建只接受文本技能；校验名称、调用名、正文长度及保留操作名，不允许覆盖已有不同内容。同名调用的相同内容重试返回原记录。删除只匹配用户 SKILL 配置，支持 ID、调用名和唯一显示名称，歧义时返回错误。
- 创建与删除沿用 settingsLock 和现有加密存储，先落盘再发布状态。不得缓存或自动重试写操作。提交前检查取消，提交开始后完成落盘与状态发布；超时不代表一定未产生副作用。
- 结果统一返回 JSON 字符串，包含技能 ID 和操作结果，明确工具目录下一轮生效。UI 立即显示持久化后的技能列表；关闭对应开关后执行层再次校验，不能仅依赖模型遵守开关。
- 表单保存对能力列表进行三方合并，保留并发新增与删除；不得覆盖新技能或恢复已删除记录，编辑冲突需提示重新打开页面。
