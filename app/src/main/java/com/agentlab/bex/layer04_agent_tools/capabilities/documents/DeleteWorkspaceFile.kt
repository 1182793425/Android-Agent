package com.agentlab.bex.layer04_agent_tools.capabilities.documents

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.documents.src.DocumentTool
import com.agentlab.bex.layer06_common.model.DocumentActions

/** 删除工作区文件或空目录，禁止删除整个工作区。 */
class DeleteWorkspaceFile(api: DocumentActions) :
    DocumentTool(
        operationDefinition(
            "delete_workspace_file",
            "删除工作区文件或空目录，禁止删除整个工作区，使用相对路径。",
            """{"path":{"type":"string","maxLength":2048}}""",
            listOf("path"),
        ),
        api,
        true,
    ) {
    override suspend fun perform(id: String, input: ToolInvocation) =
        api.delete(id, input.text("path", 2048))
}
