# BEX 对话与工具协议 v2

## 数据与调用路径

UI → ExecutionRuntime → AgentGateway → AiConnection → 厂商 API。
SQLite 中保存独立于厂商协议的 Conversation / ChatMessage，包括角色、文本、消息 ID，以及回复的提供方和模型来源。API Key 不属于会话历史。

`AiRequest` 传入完整的有序消息历史和一次请求的配置快照；`AiReply` 返回规范文本、模型来源及可选的规范工具调用。`AiConnection` 负责协议编码、网络调用、响应校验和错误映射。`AgentGateway` 是所有对话的唯一模型入口。适配器不能改写或静默丢弃历史。

## 新增模型和协议

1. 在 `layer04_agent/connections/` 新增 `AiConnection` 实现，使用唯一的 `providerId`。
2. 将 SYSTEM / USER / ASSISTANT 消息映射到目标协议。例如 Messages API 的 system 字段应从消息中显式提取；不支持的角色或消息形式必须明确报错。
3. 在 `BexApplication` 的 `AgentGateway` 中注册实例，并通过 `providerId` / `displayName` 暴露适配器元数据；设置页从执行快照读取选项，配置存储持久化所选 provider。
4. 继续使用已有 Conversation，不创建厂商私有会话副本；每次请求使用选定连接重新编码规范历史。

当前注册 DeepSeek 与通用 Chat Completions 连接；设置管理多个连接，输入区先选择连接再选择缓存目录中的具体模型。新增原生协议仍需实现适配器，不存在全厂商自动兼容。

## 支持范围和限制

- v2 在规范文本、多轮历史及系统角色之上增加有类型的 ToolCall/ToolResult/ToolExchange 与 WebEvidence。网页工具由 Agent 显式注册，执行前校验参数与开关，循环有界。不接收图片、音频或文件，不保存/迁移服务端私有会话对象。
- 模型切换保留文本历史和顺序，不保证不同模型得出相同结果，也不能消除各家上下文窗口与能力差异。
- 不自动裁剪上下文。超出服务限制时提示错误，保留本地完整历史。
- UI 接收完整文本回复，Qwen SSE 在连接内聚合；工具调用是中间状态，由 Agent 执行并继续请求，不能直接记作最终成功。截断、非法工具调用或空最终响应明确失败。失败用户消息保留，允许使用当前配置重试，不重复插入用户消息。
- 发送前先保存用户消息；网络回复归属原会话。进程退出会中断请求，重启后可重试尚未回答的消息。发送中允许切换或新建会话，禁止删除正在请求的会话；当前全局只运行一个模型请求。
- API Key 使用 Android Keystore + AES-GCM 加密保存，应用不输出凭据或厂商原始错误正文；禁用应用备份，避免密文与设备密钥失配。聊天正文以 SQLite 普通应用私有数据保存。

## DeepSeek 官方参考

- https://api-docs.deepseek.com/
- https://api-docs.deepseek.com/api/create-chat-completion/
- https://api-docs.deepseek.com/guides/multi_round_chat/

默认 DeepSeek 地址为 `https://api.deepseek.com`，具体模型来自连接目录，思考选项来自逐模型检测结果。启用网页工具时，当前注册的官方 DeepSeek 独立接口使用同一连接密钥完成搜索和网页读取。同一提供方及请求模型继续工具调用时，适配器回放标准调用/结果和 reasoning_content；实际响应模型名与请求别名分开记录，避免模型别名导致历史回放失效。切换其它模型时转为携带明确标注的网页证据文本，不把推理过程或私有响应对象强塞给其它模型。


## 网页工具调用约束

`AiRequest.tools` 声明允许的工具，`exchanges` 为当前轮已完成交换；`finishWithoutTools` 用于达到调用预算后的最终生成。UI 只收到最终 ChatMessage，工具定义、网络和循环均在 Agent 内执行。当前预算为最多 6 轮、12 次调用，相同调用本轮复用；异常和无结果均作为明确工具结果，模型不能据此声称已经验证。来源、工具证据、规范调用对和必要推理文本持久化到会话 SQLite，以支持多轮继续；老记录缺少新增字段时按空值加载。

参考：[Search/Fetch API](https://api-docs.deepseek.com/zh-cn/guides/search/)、[Tool Calls](https://api-docs.deepseek.com/zh-cn/guides/tool_calls/)、[思考模式](https://api-docs.deepseek.com/zh-cn/guides/thinking_mode/)。
