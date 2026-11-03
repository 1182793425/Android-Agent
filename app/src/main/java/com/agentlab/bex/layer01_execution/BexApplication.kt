package com.agentlab.bex.layer01_execution

import android.app.Application
import com.agentlab.bex.layer03_androidapi.DeviceInfoApi
import com.agentlab.bex.layer04_agent.AgentScheduler
import com.agentlab.bex.layer07_storage.ChatStorage

/** One process-level composition root; UI and background entry points share this runtime. */
class BexApplication : Application() {
    lateinit var executionRuntime: ExecutionRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        val storage = ChatStorage(this)
        val agentScheduler = AgentScheduler(DeviceInfoApi())
        executionRuntime = ExecutionRuntime(this, storage, agentScheduler)
    }
}
