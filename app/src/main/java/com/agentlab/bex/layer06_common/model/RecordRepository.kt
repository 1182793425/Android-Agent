package com.agentlab.bex.layer06_common.model
/** 工具通过注入契约访问加密记录，存储层负责事务和密文。 */
interface RecordRepository {
    val changes: kotlinx.coroutines.flow.Flow<String>
        get() = kotlinx.coroutines.flow.emptyFlow()

    suspend fun get(namespace: String, id: String): String? = list(namespace)[id]

    suspend fun page(namespace: String, limit: Int, offset: Int = 0): Map<String, String> { require(limit in 1..1000 && offset >= 0); return list(namespace).entries.toList().asReversed().drop(offset).take(limit).associate { it.toPair() } }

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
