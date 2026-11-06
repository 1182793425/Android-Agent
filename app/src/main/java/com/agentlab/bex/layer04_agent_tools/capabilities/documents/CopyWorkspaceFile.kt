package com.agentlab.bex.layer04_agent_tools.capabilities.documents

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.documents.src.DocumentTool
import com.agentlab.bex.layer06_common.model.DocumentActions

/** 复制工作区单个文件，不覆盖已有目标。 */
class CopyWorkspaceFile(api: DocumentActions) :
    DocumentTool(
        operationDefinition(
            "copy_workspace_file",
            "复制工作区单个文件，不覆盖已有目标，使用相对路径。",
            """{"path":{"type":"string","maxLength":2048},"destination":{"type":"string","maxLength":2048}}""",
            listOf("path", "destination"),
        ),
        api,
        true,
    ) {
    override suspend fun perform(id: String, input: ToolInvocation) =
        api.copy(id, input.text("path", 2048), input.text("destination", 2048, true))
}
