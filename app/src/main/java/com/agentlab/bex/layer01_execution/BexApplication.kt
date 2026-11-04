package com.agentlab.bex.layer01_execution

import android.app.Application
import com.agentlab.bex.layer04_agent.AgentGateway
import com.agentlab.bex.layer04_agent.connections.DeepSeekConnection
import com.agentlab.bex.layer04_agent.connections.CompatibleAiConnection
import com.agentlab.bex.layer04_agent.connections.DeepSeekWebConnection
import com.agentlab.bex.layer07_storage.*

class BexApplication : Application() {
    lateinit var runtime: ExecutionRuntime
        private set
    override fun onCreate() {
        super.onCreate()
        runtime = ExecutionRuntime(AgentGateway(listOf(DeepSeekConnection(), CompatibleAiConnection()), listOf(DeepSeekWebConnection())), ChatStorage(this), AiSettingsStorage(this))
    }
}
