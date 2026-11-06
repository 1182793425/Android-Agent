package com.agentlab.bex.layer06_common.model
interface NotificationActions {
    suspend fun show(
        conversation: String,
        key: String,
        title: String,
        text: String,
        island: Boolean,
    ): String

    suspend fun dismiss(conversation: String, key: String): String

    suspend fun requestPermission(): String

    suspend fun openListenerSettings(): String

    suspend fun captured(query: String): String

    suspend fun dismissCaptured(key: String): String
}
