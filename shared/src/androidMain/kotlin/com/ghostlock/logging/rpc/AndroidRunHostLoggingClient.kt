package com.ghostlock.logging.rpc

import com.ghostlock.plugin.host.v2.rpc.RunHostKrpcClient
import com.ghostlock.plugin.host.v2.rpc.RunExecuteRequest
import com.ghostlock.plugin.host.v2.rpc.RunHostCommand
import com.ghostlock.plugin.host.v2.rpc.WorkerEvent
import kotlinx.coroutines.flow.Flow

/** App-process facade that keeps kotlinx-rpc implementation types inside the shared Host module. */
class AndroidRunHostLoggingClient(
    private val transport: AndroidKrpcTransport,
) : AutoCloseable {
    private val client = RunHostKrpcClient(transport)

    fun connect(identity: RunLoggingIdentity, hostReplies: Flow<BarrierResult>): Flow<WorkerLogItem> =
        client.logging.connect(identity, hostReplies)

    internal fun execute(request: RunExecuteRequest, commands: Flow<RunHostCommand>): Flow<WorkerEvent> =
        client.execution.execute(request, commands)

    override fun close() {
        transport.close()
        client.close()
    }
}
