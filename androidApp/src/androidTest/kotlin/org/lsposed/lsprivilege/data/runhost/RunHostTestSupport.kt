package org.lsposed.lsprivilege.data.runhost

import org.lsposed.lsprivilege.logging.rpc.AndroidRunHostLoggingClient
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionWireCodec
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecuteRequest
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostCommand
import org.lsposed.lsprivilege.plugin.host.v2.rpc.WorkerEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform

/** Test-only adapter for assertions around the app's real composite execution call. */
internal object RunHostTestSupport {
    /** Opaque test observation; transport DTOs do not escape into assertions. */
    data class Event(
        val kind: String,
        val runId: String,
        val outcomeKind: String? = null,
        val completedValue: OperationValue? = null,
        val effect: String? = null,
        val operationFacts: List<String> = emptyList(),
        val runtimeFailure: String? = null,
    )

    fun execute(
        client: AndroidRunHostLoggingClient,
        runId: String,
        operation: OperationRef,
        request: OperationValue,
        cancel: Flow<Unit>,
    ): Flow<Event> {
        val commands = cancel.map { RunHostCommand.Cancel }
        return client.execute(
            RunExecuteRequest(
                runId,
                RunExecutionWireCodec.operationRef(operation),
                RunExecutionWireCodec.operationValue(request),
            ),
            commands,
        ).transform { event ->
            when (event) {
                is WorkerEvent.Started -> emit(Event("STARTED", event.runId))
                is WorkerEvent.Terminal -> {
                    val terminal = RunExecutionWireCodec.terminal(event.terminal)
                    val outcome = terminal.primaryOutcome
                    val completed = outcome as? OperationOutcome.Completed<*>
                    emit(
                        Event(
                            kind = "TERMINAL",
                            runId = terminal.runId,
                            outcomeKind = outcome?.javaClass?.simpleName?.uppercase(),
                            completedValue = completed?.value as? OperationValue,
                            effect = when (outcome) {
                                is OperationOutcome.Completed -> outcome.effect.name
                                is OperationOutcome.Failed -> outcome.effect.name
                                is OperationOutcome.Cancelled -> outcome.effect.name
                                is OperationOutcome.Unknown -> outcome.effect.name
                                is OperationOutcome.Refused, null -> null
                            },
                            operationFacts = terminal.facts.map { fact ->
                                "${fact.invocationId}|${fact.ref.surfaceId.pluginId}|${fact.ref.surfaceId.localId}|" +
                                    "${fact.ref.operationId.localId}|${fact.terminal.name}|${fact.effect.name}|${fact.reasonCode.orEmpty()}"
                            },
                            runtimeFailure = terminal.runtimeFailure,
                        ),
                    )
                }
            }
        }
    }
}
