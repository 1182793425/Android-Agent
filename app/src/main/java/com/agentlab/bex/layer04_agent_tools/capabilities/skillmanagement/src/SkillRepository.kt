package com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.src

import com.agentlab.bex.layer06_common.model.CapabilityConfig

/** 持久化由执行层实现；工具层不直接访问设置存储或操作任意文件。 */
interface SkillRepository {
    suspend fun createSkill(skill: CapabilityConfig): SkillMutationResult
    suspend fun deleteSkill(identifier: String): SkillMutationResult
}

data class SkillMutationResult(val skill: CapabilityConfig? = null, val changed: Boolean = false, val error: String? = null)
