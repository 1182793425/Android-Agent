package com.agentlab.bex.layer04_agent_tools.capabilities.skill

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.SkillTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 文本技能提供用户编写的执行步骤，由模型结合其他已启用工具完成任务。 */
class Skill(private val config: CapabilityConfig) : SkillTool {
    override val approvalRequired = false
    override val id = "skill_${config.id}"
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.SKILL, config.name)
    override fun timeoutMillis(call: ToolCall): Long = config.timeoutMs
    override fun discover(settings: AiSettings): List<ToolDefinition> = if (available(settings)) listOf(
        ToolDefinition(config.operation, config.description, """{"type":"object","properties":{},"additionalProperties":false}"""),
    ) else emptyList()

    override suspend fun execute(call: ToolCall, context: ToolContext): String {
        context.reportProgress(ToolProgress(ToolProgressStep.LOADING))
        if (!available(context.settings) || call.name != config.operation) return """{"error":"TOOL_DISABLED","failed":true}"""
        if (JSONObject(call.arguments).length() != 0) return """{"error":"INVALID_ARGUMENTS","failed":true}"""
        return JSONObject().put("skill", config.name).put("instructions", config.skillContent)
            .put("note", "按技能步骤结合已启用工具完成任务，仍需遵循用户授权和工具权限；此结果不代表任务已执行。").toString()
    }

    private fun available(settings: AiSettings) = config.enabled && settings.capabilityEnabled(CapabilityType.SKILL) && CapabilityCatalog.validSkill(config)
}
