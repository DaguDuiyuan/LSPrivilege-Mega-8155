package org.lsposed.lsprivilege.logging.rpc

import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostKrpcClient
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecuteRequest
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostCommand
import org.lsposed.lsprivilege.plugin.host.v2.rpc.WorkerEvent
import kotlinx.coroutines.flow.Flow

/** App-process Host facade; execution DTOs remain outside the plugin SDK and its ABI. */
class AndroidRunHostLoggingClient(
    private val transport: AndroidKrpcTransport,
) : AutoCloseable {
    private val client = RunHostKrpcClient(transport)

    fun connect(identity: RunLoggingIdentity, hostReplies: Flow<BarrierResult>): Flow<WorkerLogItem> =
        client.logging.connect(identity, hostReplies)

    /** Opens the one Host-owned execution call over the same composite transport as logging. */
    internal fun execute(request: RunExecuteRequest, commands: Flow<RunHostCommand>): Flow<WorkerEvent> =
        client.execution.execute(request, commands)

    override fun close() {
        transport.close()
        client.close()
    }
}
