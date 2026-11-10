package com.agentlab.bex.layer04_agent_tools.capabilities.documents

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.documents.src.DocumentTool
import com.agentlab.bex.layer06_common.model.DocumentActions

/** 读取工作区UTF8文本，最多120KB。 */
class ReadWorkspaceText(api: DocumentActions) :
    DocumentTool(
        operationDefinition(
            "read_workspace_text",
            "读取工作区UTF8文本，最多120KB，使用相对路径。",
            """{"path":{"type":"string","maxLength":2048}}""",
            listOf("path"),
        ),
        api,
        false,
    ) {
    override suspend fun perform(id: String, input: ToolInvocation) =
        api.read(id, input.text("path", 2048))
}
