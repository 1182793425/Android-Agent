package com.agentlab.bex.layer06_common.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class ExecutionLogEntry(val id: String = UUID.randomUUID().toString(), val time: Long = System.currentTimeMillis(),
    val conversationId: String? = null, val turnId: String? = null, val stage: String, val outcome: String,
    val location: String = "")

/** 全局结构化诊断，只记录阶段、标识、错误类型及代码位置，不记录密钥、参数或网络正文。 */
object ExecutionLog {
    private val mutable = MutableStateFlow<List<ExecutionLogEntry>>(emptyList())
    val entries = mutable.asStateFlow()
    private var sink: ((ExecutionLogEntry) -> Unit)? = null
    @Synchronized fun record(conversationId: String? = null, turnId: String? = null, stage: String,
        outcome: String, error: Throwable? = null): ExecutionLogEntry {
        val location = error?.let { failure ->
            (listOf(failure.javaClass.name) + failure.stackTrace.take(12).map { "${it.className}.${it.methodName}(${it.fileName}:${it.lineNumber})" }).joinToString("\n")
        }.orEmpty()
        val entry = ExecutionLogEntry(conversationId = conversationId, turnId = turnId, stage = stage.take(256), outcome = outcome.take(128), location = location)
        mutable.value = (mutable.value + entry).takeLast(1000)
        runCatching { sink?.invoke(entry) }
        return entry
    }
    @Synchronized fun restore(entries: List<ExecutionLogEntry>) {
        mutable.value = (entries + mutable.value).distinctBy { it.id }.sortedBy { it.time }.takeLast(1000)
    }
    @Synchronized fun attach(writer: (ExecutionLogEntry) -> Unit) {
        if (sink != null) return
        sink = writer
        mutable.value.forEach(writer)
    }
}

/** 复制正文涵盖本轮公开的全部文本段，不包含思考和工具结果。 */
fun ChatMessage.replyText(): String = trace.filter { it.kind == TraceKind.TEXT }.joinToString("\n\n") { it.text }.ifBlank { text }
