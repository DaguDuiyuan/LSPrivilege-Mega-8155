package org.lsposed.lsprivilege.plugin.host.v2.rpc

import kotlinx.rpc.krpc.KrpcTransport
import kotlinx.rpc.krpc.client.InitializedKrpcClient
import kotlinx.rpc.krpc.rpcClientConfig
import kotlinx.rpc.krpc.rpcServerConfig
import kotlinx.rpc.krpc.serialization.json.json
import kotlinx.rpc.krpc.server.KrpcServer
import kotlinx.rpc.registerService
import kotlinx.rpc.withService

internal class RunExecutionKrpcClient(transport: KrpcTransport) : InitializedKrpcClient(
    rpcClientConfig { serialization { json() } },
    transport,
) {
    val execution: RunExecutionRpc by lazy { withService<RunExecutionRpc>() }
}

internal class RunExecutionKrpcServer(
    transport: KrpcTransport,
    service: RunExecutionRpc,
) : KrpcServer(rpcServerConfig { serialization { json() } }, transport) {
    init {
        registerService<RunExecutionRpc> { service }
    }
}
