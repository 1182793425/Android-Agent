package com.agentlab.bex.layer04_agent_tools.capabilities.commandline

import com.agentlab.bex.layer04_agent_tools.ToolFailure
import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.ToolDefinition
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer05_androidapi.CommandLineApi
import com.agentlab.bex.layer06_common.model.AiSettings
import com.agentlab.bex.layer06_common.model.ToolCall
import com.agentlab.bex.layer06_common.model.CapabilityType
import com.agentlab.bex.layer06_common.model.capabilityEnabled
import com.agentlab.bex.layer06_common.model.ToolExecutionDescriptor
import com.agentlab.bex.layer06_common.model.ToolDisplayKind
import com.agentlab.bex.layer06_common.model.ToolProgress
import com.agentlab.bex.layer06_common.model.ToolProgressStep
import com.agentlab.bex.layer06_common.model.ToolProgressUnit
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import org.json.JSONException
import java.io.IOException
import java.io.File

/** 安卓命令行能力入口；所有命令以应用自身权限执行，结果统一返回 JSON 字符串。 */
class CommandLine(private val executor: CommandLineApi, private val workspaceRoot: File) : FunctionCallTool {
    override val id = "commandline"
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.ANDROID_SHELL)

    /** 保留底层进程超时后的输出收集时间，总时限仍由注册表强制执行。 */
    override fun timeoutMillis(call: ToolCall): Long {
        val requested = runCatching { JSONObject(call.arguments).optDouble("timeout_ms", 30_000.0) }
            .getOrDefault(30_000.0)
        return if (requested.isFinite() && requested in 100.0..120_000.0 && requested % 1.0 == 0.0)
            requested.toLong() + 1_000L else 31_000L
    }

    override fun discover(settings: AiSettings): List<ToolDefinition> = if (!settings.commandLineEnabled ||
        !settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) emptyList() else listOf(
        ToolDefinition(
            "android_shell",
            "在 Android 本机以应用 UID 执行非交互 Shell 命令。支持系统可用的命令、脚本、管道、变量展开与重定向。" +
                "权限与当前应用相同，不具备 adb shell 或 root 权限。每次调用是独立会话，" +
                "默认目录和 HOME 为当前对话独立 workspace。用户未指定其他位置时，文件修改应在自己的 workspace 内完成。" +
                "返回退出码、标准输出、标准错误和超时状态；输出分别最多 64 KiB。" +
                "不要修改应用设置、技能仓库或其他会话目录。此工作目录约定不是操作系统沙箱；超时仅保证终止当前 Shell，不保证终止后台子进程。",
            """{"type":"object","properties":{"command":{"type":"string","minLength":1,"maxLength":8192},"working_directory":{"type":"string","minLength":1,"maxLength":4096},"timeout_ms":{"type":"integer","minimum":100,"maximum":120000,"default":30000}},"required":["command"],"additionalProperties":false}""",
        ),
    )

    override suspend fun execute(call: ToolCall, context: ToolContext): String {
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        if (!context.settings.commandLineEnabled || !context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL))
            return error("TOOL_DISABLED")
        if (call.name != "android_shell") return error("UNKNOWN_TOOL")
        if (call.arguments.length > 12_000) return error("INVALID_ARGUMENTS")
        return try {
            val args = JSONObject(call.arguments)
            if (args.keys().asSequence().any { it !in setOf("command", "working_directory", "timeout_ms") })
                return error("INVALID_ARGUMENTS")
            val command = args.opt("command") as? String ?: return error("INVALID_COMMAND")
            if (command.isBlank() || command.length > 8192 || '\u0000' in command) return error("INVALID_COMMAND")
            val directory = if (args.has("working_directory")) {
                val value = args.opt("working_directory") as? String ?: return error("INVALID_DIRECTORY")
                if (value.isBlank() || value.length > 4096 || '\u0000' in value || !value.startsWith('/'))
                    return error("INVALID_DIRECTORY")
                value
            } else null
            val timeoutValue = if (args.has("timeout_ms")) {
                (args.opt("timeout_ms") as? Number)?.toDouble() ?: return error("INVALID_TIMEOUT")
            } else 30_000.0
            if (!timeoutValue.isFinite() || timeoutValue !in 100.0..120_000.0 || timeoutValue % 1.0 != 0.0)
                return error("INVALID_TIMEOUT")
            val conversationId = context.conversationId ?: return error("WORKSPACE_REQUIRED")
            require(conversationId.matches(Regex("[a-zA-Z0-9-]{1,80}")))
            val root = File(requireNotNull(workspaceRoot.parentFile).canonicalFile, workspaceRoot.name)
            if (root.canonicalFile != root) return error("WORKSPACE_ACCESS_DENIED")
            val workspace = File(root, conversationId)
            if (workspace.canonicalFile != workspace) return error("WORKSPACE_ACCESS_DENIED")
            if (!workspace.isDirectory && !workspace.mkdirs()) return error("WORKSPACE_CREATE_FAILED")
            val working = directory?.let { File(it).canonicalFile } ?: workspace
            require(working.isDirectory)
            context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
            val result = executor.execute(command, working.path, timeoutValue.toLong(), home = workspace, onOutputBytes = {
                context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING, it, unit = ToolProgressUnit.BYTES))
            }) { resource ->
                context.registerResource { resource.close() }
            }
            JSONObject()
                .put("exit_code", result.exitCode ?: JSONObject.NULL)
                .put("stdout", result.stdout)
                .put("stderr", result.stderr)
                .put("timed_out", result.timedOut)
                .put("stdout_truncated", result.stdoutTruncated)
                .put("stderr_truncated", result.stderrTruncated)
                .put("working_directory", result.workingDirectory)
                .put("failed", result.timedOut || result.exitCode != 0)
                .toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: JSONException) {
            ToolFailure.result(e, context.settings, "INVALID_JSON")
        } catch (e: IllegalArgumentException) {
            ToolFailure.result(e, context.settings, "INVALID_ARGUMENTS")
        } catch (e: SecurityException) {
            ToolFailure.result(e, context.settings, "PERMISSION_DENIED")
        } catch (e: IOException) {
            com.agentlab.bex.layer06_common.model.ExecutionLog.record(context.conversationId, context.turnId, "shell:${call.id}", "FAILED:COMMAND_IO_ERROR", e)
            ToolFailure.result(e, context.settings, "COMMAND_IO_ERROR")
        }
    }

    private fun error(code: String): String = JSONObject().put("error", code).put("failed", true).toString()
}
