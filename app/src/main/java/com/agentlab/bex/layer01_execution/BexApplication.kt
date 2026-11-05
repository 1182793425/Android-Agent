package com.agentlab.bex.layer01_execution

import android.app.Application
import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.connections.ResponsesConnection
import com.agentlab.bex.layer03_agent.connections.MessagesConnection
import com.agentlab.bex.layer03_agent.connections.ChatCompletionsConnection
import com.agentlab.bex.layer07_storage.*
import com.agentlab.bex.layer04_agent_tools.capabilities.commandline.CommandLine
import com.agentlab.bex.layer05_androidapi.CommandLineApi
import com.agentlab.bex.layer04_agent_tools.CapabilityCatalog
import com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.SkillManagement
import com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.src.SkillRepository
import com.agentlab.bex.layer06_common.model.CapabilityConfig

class BexApplication : Application() {
    lateinit var runtime: ExecutionRuntime
        private set
    override fun onCreate() {
        super.onCreate()
        val capabilities = listOf(
            CommandLine(CommandLineApi(filesDir), java.io.File(filesDir, "workspaces")),
            SkillManagement(object : SkillRepository {
                override suspend fun createSkill(skill: CapabilityConfig) = runtime.createSkillFromAgent(skill)
                override suspend fun deleteSkill(identifier: String) = runtime.deleteSkillFromAgent(identifier)
            }),
        )
        runtime = ExecutionRuntime(
            AgentGateway(listOf(ChatCompletionsConnection(), ResponsesConnection(), MessagesConnection()), capabilities, CapabilityCatalog::create),
            ChatStorage(this),
            AiSettingsStorage(this),
        )
    }
}
