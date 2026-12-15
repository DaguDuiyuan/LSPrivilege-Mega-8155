package org.lsposed.lsprivilege.core.runhost

import org.lsposed.lsprivilege.domain.run.LogConnector
import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import org.lsposed.lsprivilege.domain.run.LogDraft
import org.lsposed.lsprivilege.domain.run.LogEmitter
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.channels.Channel

/** RunHost-owned unlimited FIFO that drains source messages before its terminal state is published. */
internal class RunHostLogSource : LogConnector, LogEmitter {
    private val input = Channel<LogDraft>(Channel.UNLIMITED)
    private val collecting = AtomicBoolean(false)
    private val terminalLock = Any()
    private var terminal: LogConnectorEnd? = null

    override fun emit(record: LogDraft) { input.trySend(record) }

    fun finishInput() = finish(LogConnectorEnd.Drained)

    fun finishInputIncomplete(reason: String) = finish(LogConnectorEnd.Incomplete(reason))

    override suspend fun collect(emit: suspend (LogDraft) -> Unit): LogConnectorEnd {
        check(collecting.compareAndSet(false, true)) { "RunHost log source is already collecting" }
        for (draft in input) emit(draft)
        return synchronized(terminalLock) {
            terminal ?: LogConnectorEnd.Incomplete("runhost-source-closed-without-terminal")
        }
    }

    override fun close() = finish(LogConnectorEnd.Incomplete("runhost-source-aborted"))

    private fun finish(end: LogConnectorEnd) {
        val shouldClose = synchronized(terminalLock) {
            if (terminal != null) false else { terminal = end; true }
        }
        if (shouldClose) input.close()
    }
}
