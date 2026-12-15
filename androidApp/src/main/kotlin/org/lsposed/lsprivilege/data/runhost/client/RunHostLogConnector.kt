package org.lsposed.lsprivilege.data.runhost.client

import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel
import org.lsposed.lsprivilege.domain.run.LogConnector
import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import org.lsposed.lsprivilege.domain.run.LogDraft
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred

/** Session completion owner; product records flow only through the App Log4j context. */
internal class RunHostLogConnector(
    private val identity: RunHostIdentity,
) : LogConnector {
    private val collecting = AtomicBoolean(false)
    private val ended = CompletableDeferred<LogConnectorEnd>()
    private val terminal = CompletableDeferred<Unit>()
    private var terminalIdentityValid: Boolean? = null
    private var closed = false

    val terminalMarker: Deferred<Unit> = terminal
    val end: Deferred<LogConnectorEnd> = ended

    fun receiveTerminal(snapshot: RunHostSnapshotModel) {
        synchronized(this) {
            if (!closed) {
                terminalIdentityValid = snapshot.identity == identity
                terminal.complete(Unit)
            }
        }
    }

    fun finishDrained() = finish(
        if (terminalIdentityValid == true) LogConnectorEnd.Drained
        else LogConnectorEnd.Incomplete("runhost-log-terminal-identity"),
    )

    fun finishIncomplete(reason: String) = finish(LogConnectorEnd.Incomplete(reason))

    @Suppress("UNUSED_PARAMETER")
    override suspend fun collect(emit: suspend (LogDraft) -> Unit): LogConnectorEnd {
        check(collecting.compareAndSet(false, true)) { "RunHost log connector is already collecting" }
        return try {
            ended.await()
        } catch (cancelled: CancellationException) {
            val result = LogConnectorEnd.Incomplete("runhost-log-collection-cancelled")
            ended.complete(result)
            throw cancelled
        } catch (problem: Throwable) {
            LogConnectorEnd.Incomplete("runhost-log-collection-${problem::class.java.simpleName}")
                .also(ended::complete)
        } finally {
            if (!ended.isCompleted) ended.complete(LogConnectorEnd.Incomplete("runhost-log-collection-stopped"))
        }
    }

    override fun close() = finishIncomplete("runhost-log-connector-aborted")

    private fun finish(result: LogConnectorEnd) {
        synchronized(this) {
            if (closed) return
            closed = true
            ended.complete(result)
        }
    }
}
