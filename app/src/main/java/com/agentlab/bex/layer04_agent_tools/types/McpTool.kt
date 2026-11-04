package com.agentlab.bex.layer04_agent_tools.types

import com.agentlab.bex.layer04_agent_tools.AgentTool
import com.agentlab.bex.layer06_common.model.CapabilityType

/** MCP 能力接口，实现类负责远端协议转换。注册、发现、调用、超时处理及资源释放统一继承 AgentTool。 */
interface McpTool : AgentTool {
    override val type: CapabilityType get() = CapabilityType.MCP
}
