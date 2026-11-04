package com.agentlab.bex.layer04_agent_tools.types

import com.agentlab.bex.layer04_agent_tools.AgentTool
import com.agentlab.bex.layer06_common.model.CapabilityType

/** 函数调用能力接口，实现类负责本地函数或厂商 API 调用。注册、发现、调用、超时处理及资源释放统一继承 AgentTool。 */
interface FunctionCallTool : AgentTool {
    override val type: CapabilityType get() = CapabilityType.FUNCTION_CALL
}
