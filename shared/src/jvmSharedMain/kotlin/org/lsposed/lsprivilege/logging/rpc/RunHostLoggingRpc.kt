package org.lsposed.lsprivilege.logging.rpc

import kotlinx.coroutines.flow.Flow
import kotlinx.rpc.annotations.Rpc
import kotlinx.serialization.Serializable

/** Run-local identity for one Host internal logging call. */
@Serializable
data class RunLoggingIdentity(val runId: String, val generation: Long) {
    init {
        require(runId.isNotBlank())
        require(generation >= 0)
    }
}

@Serializable
data class LogRecord(
    val loggerName: String,
    val level: String,
    val message: String,
    val sourceCategory: String,
    val marker: String?,
    val context: Map<String, String>,
    val throwable: String?,
    val truncated: Boolean = false,
) {
    init {
        require(loggerName.isNotBlank())
        require(level in setOf("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL"))
        require(sourceCategory in LOG_SOURCE_CATEGORIES)
        require(message.encodeToByteArray().size <= 4_096)
        require(context.size <= 24)
        require(context.all { (key, value) ->
            key.isNotBlank() && key.encodeToByteArray().size <= 96 && value.encodeToByteArray().size <= 256
        })
        require(estimatedUtf8Bytes() <= MAX_RECORD_BYTES)
    }

    private fun estimatedUtf8Bytes(): Int =
        loggerName.encodeToByteArray().size + level.length + sourceCategory.length + message.encodeToByteArray().size +
            (marker?.encodeToByteArray()?.size ?: 0) + (throwable?.encodeToByteArray()?.size ?: 0) +
            context.entries.sumOf { (key, value) -> key.encodeToByteArray().size + value.encodeToByteArray().size }

    companion object {
        const val MAX_RECORD_BYTES = 8 * 1024
        val LOG_SOURCE_CATEGORIES = setOf("KOTLIN", "NATIVE", "SHELL")
    }
}

@Serializable
data class BarrierRequest(val id: Long, val workerLogIncomplete: Boolean = false) {
    init { require(id > 0) }
}

@Serializable
data class BarrierResult(val id: Long, val complete: Boolean, val failedSinks: List<String> = emptyList()) {
    init { require(id > 0 && failedSinks.size <= 64) }
}

@Serializable
sealed interface WorkerLogItem {
    @Serializable data class Record(val value: LogRecord) : WorkerLogItem
    @Serializable data class Barrier(val value: BarrierRequest) : WorkerLogItem
}

/** Host-only logging RPC; this contract is never exposed by plugin SDK or ABI. */
@Rpc
interface RunHostLoggingRpc {
    fun connect(identity: RunLoggingIdentity, hostReplies: Flow<BarrierResult>): Flow<WorkerLogItem>
}
