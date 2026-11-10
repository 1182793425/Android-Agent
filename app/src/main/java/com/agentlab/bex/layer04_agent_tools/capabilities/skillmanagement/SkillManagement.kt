package com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.src.SkillRepository
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import org.json.JSONException

/** 底座自带的技能创建与删除函数；仅管理用户文本技能，不创建函数调用或 MCP 服务。 */
class SkillManagement(private val repository: SkillRepository) : FunctionCallTool {
    override val id = "skillmanagement"
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(
        if (call.name == "create_skill") ToolDisplayKind.CREATE_SKILL else ToolDisplayKind.DELETE_SKILL)

    override fun discover(settings: AiSettings): List<ToolDefinition> = buildList {
        if (!settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) return@buildList
        if (settings.skillCreationEnabled) add(ToolDefinition("create_skill",
            "创建并持久保存用户文本技能。提供名称、用途和 Markdown 步骤，默认启用，可选指定唯一调用名。" +
                "不执行附带代码；技能从下一轮对话注册。已有相同技能返回原记录，不覆盖不同内容。",
            """{"type":"object","properties":{"name":{"type":"string","minLength":1,"maxLength":128},"description":{"type":"string","minLength":1,"maxLength":1000},"content":{"type":"string","minLength":1,"maxLength":8000},"operation":{"type":"string","minLength":1,"maxLength":64},"enabled":{"type":"boolean"}},"required":["name","description","content"],"additionalProperties":false}"""))
        if (settings.skillDeletionEnabled) add(ToolDefinition("delete_skill",
            "删除已保存的用户技能。identifier 可填写技能 ID、调用名称或唯一显示名称。仅删除技能配置，" +
                "不会删除函数调用、MCP 服务、内建能力或任意文件；删除从下一轮工具目录生效。",
            """{"type":"object","properties":{"identifier":{"type":"string","minLength":1,"maxLength":128}},"required":["identifier"],"additionalProperties":false}"""))
    }

    override suspend fun execute(call: ToolCall, context: ToolContext): String {
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        if (!context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) return error("TOOL_DISABLED")
        if (call.arguments.length > 12_000) return error("INVALID_ARGUMENTS")
        return try {
            val args = JSONObject(call.arguments)
            val mutation = when (call.name) {
                "create_skill" -> {
                    if (!context.settings.skillCreationEnabled) return error("TOOL_DISABLED")
                    if (args.keys().asSequence().any { it !in setOf("name", "description", "content", "operation", "enabled") }) return error("INVALID_ARGUMENTS")
                    val name = (args.opt("name") as? String)?.trim() ?: return error("INVALID_ARGUMENTS")
                    val description = (args.opt("description") as? String)?.trim() ?: return error("INVALID_ARGUMENTS")
                    val content = args.opt("content") as? String ?: return error("INVALID_ARGUMENTS")
                    if (name.isBlank() || name.length > 128 || description.isBlank() || description.length > 1000 || content.isBlank() || content.length > 8000)
                        return error("INVALID_ARGUMENTS")
                    val operation = if (args.has("operation")) (args.opt("operation") as? String)?.trim()
                        ?: return error("INVALID_ARGUMENTS") else automaticOperation(name)
                    val enabled = if (args.has("enabled")) args.opt("enabled") as? Boolean ?: return error("INVALID_ARGUMENTS") else true
                    val skill = CapabilityConfig(type = CapabilityType.SKILL, name = name, description = description,
                        skillContent = content, operation = operation, enabled = enabled)
                    if (!CapabilityCatalog.validSkill(skill)) return error("INVALID_SKILL")
                    context.reportProgress(ToolProgress(ToolProgressStep.SAVING))
                    repository.createSkill(skill)
                }
                "delete_skill" -> {
                    if (!context.settings.skillDeletionEnabled) return error("TOOL_DISABLED")
                    if (args.length() != 1 || !args.has("identifier")) return error("INVALID_ARGUMENTS")
                    val identifier = (args.opt("identifier") as? String)?.trim() ?: return error("INVALID_ARGUMENTS")
                    if (identifier.isBlank() || identifier.length > 128) return error("INVALID_ARGUMENTS")
                    context.reportProgress(ToolProgress(ToolProgressStep.DELETING))
                    repository.deleteSkill(identifier)
                }
                else -> return error("UNKNOWN_TOOL")
            }
            mutation.error?.let { return error(it) }
            val skill = mutation.skill ?: return error("SKILL_STORAGE_ERROR")
            JSONObject().put("skill_id", skill.id).put("name", skill.name).put("operation", skill.operation)
                .put(if (call.name == "create_skill") "created" else "deleted", mutation.changed)
                .apply { if (call.name == "create_skill") put("already_exists", !mutation.changed) }
                .put("enabled", skill.enabled).put("effective_from", "next_turn").put("failed", false).toString()
        } catch (e: CancellationException) { throw e
        } catch (e: JSONException) { com.agentlab.bex.layer04_agent_tools.ToolFailure.result(e, context.settings, "INVALID_ARGUMENTS")
        } catch (e: Exception) { com.agentlab.bex.layer04_agent_tools.ToolFailure.result(e, context.settings, "SKILL_STORAGE_ERROR") }
    }

    /** 自动调用名只由显示名生成，重试同一创建请求不会产生新的调用名。 */
    private fun automaticOperation(name: String): String = "skill_" + java.security.MessageDigest.getInstance("SHA-256")
        .digest(name.toByteArray(Charsets.UTF_8)).take(8).joinToString("") { "%02x".format(it) }

    private fun error(code: String): String = JSONObject().put("error", code).put("failed", true).toString()
}
