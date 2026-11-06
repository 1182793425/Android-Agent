package com.agentlab.bex.layer06_common.model
/** 工具通过注入契约访问加密记录，存储层负责事务和密文。 */
interface RecordRepository {
    val changes: kotlinx.coroutines.flow.Flow<String>
        get() = kotlinx.coroutines.flow.emptyFlow()

    suspend fun get(namespace: String, id: String): String? = list(namespace)[id]

    suspend fun list(namespace: String): Map<String, String>

    suspend fun put(namespace: String, id: String, value: String)

    suspend fun delete(namespace: String, id: String)

    suspend fun compareAndSet(
        namespace: String,
        id: String,
        expected: String,
        replacement: String,
    ): Boolean
}
