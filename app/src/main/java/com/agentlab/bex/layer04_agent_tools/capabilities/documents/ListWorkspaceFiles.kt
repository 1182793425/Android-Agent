package com.agentlab.bex.layer04_agent_tools.capabilities.documents

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.documents.src.DocumentTool
import com.agentlab.bex.layer06_common.model.DocumentActions

/** 列举当前会话工作区目录，不包含手机其他目录。 */
class ListWorkspaceFiles(api: DocumentActions) :
    DocumentTool(
        operationDefinition(
            "list_workspace_files",
            "列举当前会话工作区目录，不包含手机其他目录，使用相对路径。",
            """{"path":{"type":"string","maxLength":2048}}""",
            listOf("path"),
        ),
        api,
        false,
    ) {
    override suspend fun perform(id: String, input: ToolInvocation) =
        api.list(id, input.text("path", 2048))
}
