package com.agentlab.bex.layer06_common.model

/** 定位只获取本次位置，不持续跟踪。 */
interface LocationActions {
    suspend fun current(): String
}
