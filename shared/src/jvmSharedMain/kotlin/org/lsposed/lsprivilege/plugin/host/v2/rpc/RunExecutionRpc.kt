package org.lsposed.lsprivilege.plugin.host.v2.rpc

import kotlinx.coroutines.flow.Flow
import kotlinx.rpc.annotations.Rpc

@Rpc
internal interface RunExecutionRpc {
    fun execute(request: RunExecuteRequest, hostCommands: Flow<RunHostCommand>): Flow<WorkerEvent>
}
