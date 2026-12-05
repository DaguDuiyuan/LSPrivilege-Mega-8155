package com.ghostlock.logging.rpc

import kotlinx.coroutines.flow.Flow

/** App-process facade that keeps kotlinx-rpc implementation types inside the shared Host module. */
class AndroidRunHostLoggingClient(
    private val transport: AndroidKrpcTransport,
) : AutoCloseable {
    private val client = RunLoggingKrpcClient(transport)

    fun connect(identity: RunLoggingIdentity, hostReplies: Flow<BarrierResult>): Flow<WorkerLogItem> =
        client.logging.connect(identity, hostReplies)

    override fun close() {
        client.close()
        transport.abort()
    }
}
