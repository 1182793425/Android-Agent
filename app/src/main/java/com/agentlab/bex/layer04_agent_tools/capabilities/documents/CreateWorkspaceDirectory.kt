package com.agentlab.bex.layer04_agent_tools.capabilities.documents

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.documents.src.DocumentTool
import com.agentlab.bex.layer06_common.model.DocumentActions

/** 在当前工作区创建目录。 */
class CreateWorkspaceDirectory(api: DocumentActions) :
    DocumentTool(
        operationDefinition(
            "create_workspace_directory",
            "在当前工作区创建目录，使用相对路径。",
            """{"path":{"type":"string","maxLength":2048}}""",
            listOf("path"),
        ),
        api,
        true,
    ) {
    override suspend fun perform(id: String, input: ToolInvocation) =
        api.directory(id, input.text("path", 2048))
}
