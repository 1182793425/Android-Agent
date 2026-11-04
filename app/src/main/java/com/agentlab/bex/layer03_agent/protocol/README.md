# BEX 对话与工具协议

## 调用路径

UI → ExecutionRuntime → AgentGateway → 按 ConversationProtocol 注册的 AiConnection → API。

适配层按协议划分，厂商只属于连接配置。比如 DeepSeek 与某个自建 OpenAI 兼容服务可以共用 ChatCompletionsConnection，使用不同地址和密钥；同一服务的不同 API 可以保存为使用不同协议的连接。

## 协议实现

| 配置协议 | 实现类 | 默认生成路径 | 工具交换格式 |
| --- | --- | --- | --- |
| OpenAI Chat Completions | ChatCompletionsConnection | /chat/completions | tool_calls / tool 消息 |
| OpenAI Responses | ResponsesConnection | /responses | function_call / function_call_output |
| Anthropic Messages | MessagesConnection | /messages | tool_use / tool_result 内容块 |

路径追加到用户配置的 API 根地址。通常地址包含 /v1；也接受完整生成端点，ConnectionValidation 统一去除已知生成路径再拼接目标路径。禁止重定向转发凭据。

ProviderPresets 只保存厂商的默认地址、协议和可选思考参数格式，不包含厂商请求实现。AiConnection 的注册键是 protocol，不是 providerId。AgentGateway 的聊天和连接测试均按该键选择实现，不根据模型名称推断协议，也不静默回退协议。

## 配置与界面

连接编辑页可以选择厂商预设、独立选择对话协议、修改地址、填写密钥和可选测试模型 ID。Chat Completions 可单独选择思考参数扩展格式；Messages 可填写 anthropic-version，默认使用 2023-06-01 与 x-api-key。

模型目录按连接的协议请求。服务未提供模型目录接口时，可手动填写测试模型 ID；此时目录端点明确拒绝不会阻止生成测试。聊天输入区仍以连接和模型共同定位，配置中的 model 表示上次使用或测试模型。

协议、地址、密钥和思考参数格式变更会使旧检测结果失效；目录指纹包含协议及适用 API 版本。旧连接缺少协议字段时保留为 Chat Completions，并迁移对应目录指纹。配置与密钥继续通过 Android Keystore 加密保存。

## 工具与推理续接

统一使用 ToolCall、ToolResult、ToolExchange 和 WebEvidence。Agent Loop 从工具注册表获取能力，执行轮数和调用次数有上限，协议适配器只负责格式转换。

Responses 使用 store=false，当前轮续接完整 output 及加密推理项。Messages 当前轮续接完整 content 块，以保留工具调用和推理签名。AiReply.continuation → 当前轮 ToolExchange.continuation 仅存在于执行内存；最终消息清除此字段，数据库序列化不保存它。切换协议或模型时只重新编码规范文本和已有证据，不注入其他协议私有对象。

Chat Completions 的思考扩展由 ReasoningDialect 控制。DeepSeek 格式的 reasoning_content 回传属于该协议扩展，不是单独的厂商适配器。三种协议的流式事件由 connections/streaming/ 下的聚合器处理，AiRequest.onProgress 上报当前请求累计文本与思考，AiReply 仍表示通过协议校验的完整结果。

Chat Completions 按 index 聚合 tool_calls，接收 [DONE] 后校验 finish_reason；Responses 展示文本增量，以 response.completed 中的完整 output 保留函数参数与加密推理项；Messages 按内容块聚合文本、思考、签名和工具 JSON，在 message_stop 后校验 stop_reason。未完整结束的响应不会执行工具。

ExecutionRuntime 使用合并通道按约 40 毫秒将快照发布到所属会话的临时输出，不积压 token 事件。正常结束后用同一消息 ID 替换为正式回答并保存；停止、断流或错误清除临时输出，保留用户消息供重试，不保存或重新发送不完整回答。传输取消立即关闭 HTTP 连接，不自动降级或重试。

AgentProgress 同时承载本轮阶段和累计 ToolExecutionStatus 列表，Loop 仅转发工具注册表的统一状态，不识别具体能力。执行层以独立 liveState 向聊天时间线发布高频文字和工具状态，不驱动设置页和输入区刷新。完整回答的安全工具终态通过 ChatMessage.toolExecutions 保存，不进入模型请求或协议续接对象。

系统前置提示统一由 prompt/AgentPromptBuilder 生成，稳定规则与本轮模型、日期/时区分开；要求只按任务做有界检查、根据实际工具结果判断是否成功，不假设本项目没有的 Root/GUI 等能力，也不重复用正文播报界面已有的工具进度。

## 范围与限制

当前支持文本、多轮历史、自定义工具调用和三种协议的 SSE 流式对话，检测请求可使用非流式响应。Messages 思考参数使用 adaptive，是否支持由当前模型检测结果决定。未实现多模态、原生托管工具、全部厂商扩展或所有思考模式。截断、不完整响应、非法工具调用和空最终响应明确失败，不静默裁剪对话历史。

协议新增时，在 connections/ 中实现 AiConnection 并按唯一 protocol 注册；若只是已支持协议的新服务，添加预设或配置连接即可。

## 官方依据

- [OpenAI 流式输出](https://developers.openai.com/api/docs/guides/streaming-responses)
- [Anthropic 流式消息](https://platform.claude.com/docs/en/build-with-claude/streaming)

- [OpenAI 函数调用](https://developers.openai.com/api/docs/guides/function-calling)
- [OpenAI 推理与无状态续接](https://developers.openai.com/api/docs/guides/reasoning)
- [Anthropic Messages](https://platform.claude.com/docs/en/api/messages/create)
- [Anthropic API 版本](https://platform.claude.com/docs/en/api/versioning)
- [Anthropic 认证](https://platform.claude.com/docs/en/api/overview)
