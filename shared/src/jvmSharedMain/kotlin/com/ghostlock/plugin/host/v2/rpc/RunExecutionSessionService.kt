package com.ghostlock.plugin.host.v2.rpc

import com.ghostlock.plugin.host.v2.FrozenOperationInvocation
import com.ghostlock.plugin.host.v2.MaterializedRunWorkspace
import com.ghostlock.plugin.host.v2.ModuleClassLoaderFactory
import com.ghostlock.plugin.host.v2.PluginRunRuntime
import com.ghostlock.plugin.host.v2.PluginRunSession
import com.ghostlock.plugin.host.v2.PluginRuntimeEnvironment
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class RunExecutionSessionService(
    private val workspace: MaterializedRunWorkspace,
    private val classLoaders: ModuleClassLoaderFactory,
    private val environment: PluginRuntimeEnvironment,
    private val testHooks: RunExecutionSessionTestHooks = RunExecutionSessionTestHooks(),
) : AutoCloseable {
    private var executeClaimed = false
    private var closed = false
    private var session: PluginRunSession? = null
    private var workspaceOwned = true

    val rpc: RunExecutionRpc = object : RunExecutionRpc {
        override fun execute(
            request: RunExecuteRequest,
            hostCommands: Flow<RunHostCommand>,
        ): Flow<WorkerEvent> = executeOnce(request, hostCommands)
    }

    private fun executeOnce(
        request: RunExecuteRequest,
        hostCommands: Flow<RunHostCommand>,
    ): Flow<WorkerEvent> = channelFlow {
        val runSession = openSession(request)
        var commandJob: Job? = null
        try {
            testHooks.afterSessionOpenedBeforeStarted?.invoke(runSession)
            send(WorkerEvent.Started(workspace.runId))
            commandJob = launch {
                try {
                    hostCommands.collect { command ->
                        when (command) {
                            RunHostCommand.Cancel -> runSession.requestStop()
                        }
                    }
                } finally {
                    runSession.requestStop()
                }
            }
            send(WorkerEvent.Terminal(RunExecutionWireCodec.terminal(runSession.await())))
        } finally {
            runSession.requestStop()
            withContext(NonCancellable) {
                commandJob?.cancelAndJoin()
            }
        }
    }

    @Synchronized
    private fun openSession(request: RunExecuteRequest): PluginRunSession {
        synchronized(this) {
            check(!closed) { "run execution service is closed" }
            check(!executeClaimed) { "run execution service accepts exactly one execute call" }
            executeClaimed = true
        }
        require(request.runId == workspace.runId) { "run execution RPC runId mismatch" }
        val invocation = FrozenOperationInvocation(
            RunExecutionWireCodec.operationRef(request.operation),
            RunExecutionWireCodec.operationValue(request.request),
        )
        val opened = try {
            val runtime = PluginRunRuntime.open(workspace, invocation, classLoaders, environment)
            if (
                testHooks.beforeSessionCloseTerminalAwait != null ||
                testHooks.afterTerminalReadyBeforePublish != null ||
                testHooks.afterCloseReadyDecisionBeforeAwait != null
            ) {
                runtime.startWithTerminalHooksForTest(
                    testHooks.beforeSessionCloseTerminalAwait,
                    testHooks.afterTerminalReadyBeforePublish,
                    testHooks.afterCloseReadyDecisionBeforeAwait,
                )
            } else {
                runtime.start()
            }
        } catch (error: Throwable) {
            synchronized(this) { workspaceOwned = false }
            try {
                workspace.close()
            } catch (cleanup: Throwable) {
                error.addSuppressed(cleanup)
            }
            throw error
        }
        synchronized(this) {
            workspaceOwned = false
            session = opened
        }
        return opened
    }

    override fun close() {
        val (active, closeWorkspace) = synchronized(this) {
            if (closed) return
            closed = true
            session to workspaceOwned.also { workspaceOwned = false }
        }
        if (active != null) {
            active.close()
        }
        if (closeWorkspace) workspace.close()
    }
}

internal data class RunExecutionSessionTestHooks(
    val afterSessionOpenedBeforeStarted: (suspend (PluginRunSession) -> Unit)? = null,
    val beforeSessionCloseTerminalAwait: (() -> Unit)? = null,
    val afterTerminalReadyBeforePublish: (suspend () -> Unit)? = null,
    val afterCloseReadyDecisionBeforeAwait: ((Boolean) -> Unit)? = null,
)
