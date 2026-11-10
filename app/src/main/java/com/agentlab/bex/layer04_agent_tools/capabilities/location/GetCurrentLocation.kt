package com.agentlab.bex.layer04_agent_tools.capabilities.location

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 每次定位经过统一批准；系统权限与应用批准分别检查。 */
class GetCurrentLocation(private val api: LocationActions) : FunctionCallTool {
    override val id = "get_current_location"
    private val definition =
        operationDefinition(
            id,
            "获取设备本次位置，返回 WGS84 经纬度、精度和测量时间；仅前台可用，需要用户位置权限，不持续追踪。",
            "{}",
            emptyList(),
        )

    override fun discover(settings: AiSettings) =
        if (settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition)
        else emptyList()

    override fun executionDescriptor(call: ToolCall) =
        ToolExecutionDescriptor(ToolDisplayKind.OTHER, call.name)

    override suspend fun execute(call: ToolCall, context: ToolContext): String =
        try {
            require(
                call.name == id && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)
            )
            ToolInvocation(call, context).validate(definition)
            context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
            context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
            context.ensureActive()
            api.current()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
