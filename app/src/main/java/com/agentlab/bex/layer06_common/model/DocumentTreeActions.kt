package com.agentlab.bex.layer06_common.model
interface DocumentTreeActions {
    suspend fun list(conversation: String, uri: String): String

    suspend fun read(conversation: String, uri: String): String

    suspend fun write(conversation: String, uri: String, text: String): String
}
