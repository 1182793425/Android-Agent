package com.agentlab.bex.layer06_common.model
interface TaskSchedulerActions {
    suspend fun enqueue(id: String, delayMillis: Long)

    suspend fun cancel(id: String)
}

interface TaskActions {
    suspend fun create(conversation: String, question: String, delaySeconds: Long): String

    suspend fun list(conversation: String): String

    suspend fun cancel(conversation: String, id: String): String
}
