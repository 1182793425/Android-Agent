package com.agentlab.bex.layer06_common.model
interface DocumentActions {
    suspend fun list(conversationId: String, path: String): String

    suspend fun read(conversationId: String, path: String): String

    suspend fun write(conversationId: String, path: String, text: String): String

    suspend fun directory(conversationId: String, path: String): String

    suspend fun copy(conversationId: String, path: String, destination: String): String

    suspend fun move(conversationId: String, path: String, destination: String): String

    suspend fun delete(conversationId: String, path: String): String
}
