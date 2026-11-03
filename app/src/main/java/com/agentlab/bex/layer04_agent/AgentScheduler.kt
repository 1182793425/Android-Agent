package com.agentlab.bex.layer04_agent

import com.agentlab.bex.layer03_androidapi.DeviceInfoApi
import com.agentlab.bex.layer05_common.model.AgentReply

/** Agent 调度层：决定把用户输入交给哪种能力处理。当前用本地规则代替模型。 */
class AgentScheduler(
    private val deviceInfoApi: DeviceInfoApi,
) {
    fun respond(userText: String): AgentReply =
        if (userText.equals(DEVICE_INFO_COMMAND, ignoreCase = true)) {
            AgentReply.DeviceInfoResult(deviceInfoApi.readDeviceInfo())
        } else {
            AgentReply.Demo
        }

    private companion object {
        const val DEVICE_INFO_COMMAND = "/device"
    }
}
