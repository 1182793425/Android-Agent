package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** 所有能力共享的异常出口；模型收到脱敏原因，持久日志仅保存类型和代码位置。 */
internal object ToolFailure {
    fun rethrowFatal(error: Throwable) {
        if (error is CancellationException || error is VirtualMachineError || error is ThreadDeath) throw error
    }

    fun result(error: Throwable, settings: AiSettings, code: String = "TOOL_EXECUTION_FAILED"): String {
        rethrowFatal(error)
        val causes = generateSequence(error) { it.cause }.take(8).toList()
        val permission = causes.any { it is SecurityException ||
            it.message.orEmpty().contains(Regex("(?i)permission denied|EACCES|EPERM|operation not permitted")) }
        return JSONObject().put("error", if (permission) "PERMISSION_DENIED" else code)
            .put("failed", true).put("verified", false)
            .put("exception", error.javaClass.simpleName)
            .put("reason", ToolInvocationPreview.sanitize(causes.joinToString("; ") {
                "${it.javaClass.simpleName}: ${it.message.orEmpty()}"
            }, settings))
            .put("permission_denied", permission).toString()
    }
}
