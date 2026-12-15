package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.logging.rpc.BarrierResult
import org.lsposed.lsprivilege.logging.rpc.ChannelKrpcTransport
import org.lsposed.lsprivilege.logging.rpc.RunHostLoggingSession
import org.lsposed.lsprivilege.logging.rpc.RunLoggingIdentity
import org.lsposed.lsprivilege.logging.rpc.WorkerLogItem
import org.lsposed.lsprivilege.plugin.host.v2.rpc.OperationRefWire
import org.lsposed.lsprivilege.plugin.host.v2.rpc.OperationCallerWire
import org.lsposed.lsprivilege.plugin.host.v2.rpc.OperationValueWire
import org.lsposed.lsprivilege.plugin.host.v2.rpc.PluginRunTerminalWire
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecuteRequest
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionRpc
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostCommand
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostKrpcClient
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostKrpcServer
import org.lsposed.lsprivilege.plugin.host.v2.rpc.WorkerEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.rpc.krpc.KrpcTransportMessage

class RunHostKrpcTest {
    @Test
    fun `one client and server carry independent logging and execution calls`() = runBlocking {
        val hostToWorker = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val workerToHost = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val hostTransport = ChannelKrpcTransport(workerToHost, hostToWorker, coroutineContext)
        val workerTransport = ChannelKrpcTransport(hostToWorker, workerToHost, coroutineContext)
        val identity = RunLoggingIdentity("composite-run", 1)
        val logging = RunHostLoggingSession(identity)
        val execution = object : RunExecutionRpc {
            override fun execute(
                request: RunExecuteRequest,
                hostCommands: Flow<RunHostCommand>,
            ): Flow<WorkerEvent> = channelFlow {
                send(WorkerEvent.Started(request.runId))
                check(hostCommands.first() == RunHostCommand.Cancel)
                send(
                    WorkerEvent.Terminal(
                        PluginRunTerminalWire(
                            request.runId,
                            primaryOutcome = null,
                            facts = emptyList(),
                            runtimeFailure = null,
                        ),
                    ),
                )
            }
        }
        val server = RunHostKrpcServer(workerTransport, logging.service, execution)
        val client = RunHostKrpcClient(hostTransport)
        val replies = Channel<BarrierResult>(Channel.UNLIMITED)
        val records = mutableListOf<String>()
        val logCall = launch {
            client.logging.connect(identity, replies.receiveAsFlow()).collect { item ->
                when (item) {
                    is WorkerLogItem.Record -> records += item.value.message
                    is WorkerLogItem.Barrier -> replies.send(BarrierResult(item.value.id, complete = true))
                }
            }
        }
        val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
        val request = RunExecuteRequest(
            "composite-run",
            OperationCallerWire(
                "com.example", "fixture", 1, "ANDROID", "ARM64", 31,
                "main", "lsprivilege.consumer", "fixture-consumer",
            ),
            OperationRefWire("dev.test.surface", "run"),
            OperationValueWire.Null,
        )
        val events = async { client.execution.execute(request, commands.receiveAsFlow()).toList() }
        try {
            logging.logger("lsprivilege.test.composite").info("record")
            assertTrue(logging.awaitFlushed().complete)
            assertEquals(listOf("record"), records)
            commands.send(RunHostCommand.Cancel)
            val result = events.await()
            assertIs<WorkerEvent.Started>(result.first())
            assertEquals("composite-run", assertIs<WorkerEvent.Terminal>(result.last()).terminal.runId)
            assertFalse(logCall.isCompleted, "execution Cancel must not terminate logging")
        } finally {
            logging.close()
            logCall.join()
            client.close()
            server.close()
            hostTransport.close()
            workerTransport.close()
        }
    }
}
