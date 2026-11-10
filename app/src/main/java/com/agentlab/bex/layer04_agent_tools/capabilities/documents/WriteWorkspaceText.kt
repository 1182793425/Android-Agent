package com.agentlab.bex.layer04_agent_tools.capabilities.documents

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.documents.src.DocumentTool
import com.agentlab.bex.layer06_common.model.DocumentActions

/** 创建或替换当前工作区文本文件。 */
class WriteWorkspaceText(api: DocumentActions) :
    DocumentTool(
        operationDefinition(
            "write_workspace_text",
            "创建或替换当前工作区文本文件，使用相对路径。",
            """{"path":{"type":"string","maxLength":2048},"text":{"type":"string","maxLength":100000}}""",
            listOf("path", "text"),
        ),
        api,
        true,
    ) {
    override suspend fun perform(id: String, input: ToolInvocation) =
        api.write(id, input.text("path", 2048), input.text("text", 100_000))
}
