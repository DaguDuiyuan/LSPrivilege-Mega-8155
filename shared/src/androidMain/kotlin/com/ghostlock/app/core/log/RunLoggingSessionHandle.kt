package com.ghostlock.app.core.log

import com.ghostlock.app.domain.run.RunSessionState
import com.ghostlock.app.domain.settings.TerminalLogLevel

/** Frozen identity and output policy for one accepted run. */
data class RunLoggingRequest(
    val identity: RunIdentity,
    val backendKey: String,
    val minimumLevel: TerminalLogLevel,
    val showTimestamp: Boolean,
    val automaticExport: Boolean,
    val exportLocation: String,
)

/** Execution owner boundary for establishing run identity and queuing its end. */
interface RunLoggingSessionHandle : AutoCloseable {
    val identity: RunIdentity
    fun <T> withContext(origin: Int? = null, sourceElapsedMs: Long? = null, action: () -> T): T
    override fun close()
}

/** Output owner creates sessions; execution owner never receives appenders or storage handles. */
interface RunLoggingSessionFactory {
    fun openRun(request: RunLoggingRequest, context: RunSessionState): RunLoggingSessionHandle
    fun clearVisibleRun()
}
