package com.ghostlock.app.data.logging

import com.ghostlock.app.data.runhost.frozenAndroidPluginMessages
import com.ghostlock.app.data.runhost.StableAndroidRunExecutionEndpoint
import com.ghostlock.plugin.api.v2.PluginValue
import com.ghostlock.plugin.host.v2.rpc.OperationRefWire
import com.ghostlock.plugin.host.v2.rpc.OperationCallerWire
import com.ghostlock.plugin.host.v2.rpc.OperationValueWire
import com.ghostlock.plugin.host.v2.rpc.RunExecuteRequest
import com.ghostlock.plugin.host.v2.rpc.RunExecutionRpc
import com.ghostlock.plugin.host.v2.rpc.RunHostCommand
import com.ghostlock.plugin.host.v2.rpc.RunHostKrpcClient
import com.ghostlock.plugin.host.v2.rpc.RunHostKrpcServer
import com.ghostlock.plugin.host.v2.rpc.WorkerEvent
import com.ghostlock.logging.rpc.LogRecord
import com.ghostlock.logging.rpc.ChannelKrpcTransport
import com.ghostlock.logging.rpc.RunHostLoggingSession
import com.ghostlock.logging.rpc.RunLoggingIdentity
import com.ghostlock.logging.rpc.replayRemoteLog
import com.ghostlock.logging.runtime.IsolatedLog4jContext
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.rpc.krpc.KrpcTransportMessage
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class RunHostLoggingHostTest {
    @Test
    fun stableEndpointFailsBeforeAttachThenUsesOneCompositeInvocationWithoutSyntheticReplay() = runBlocking {
        val endpoint = StableAndroidRunExecutionEndpoint()
        val identity = RunLoggingIdentity("a".repeat(32), 1)
        val logging = RunHostLoggingSession(identity)
        val hostToWorker = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val workerToHost = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val hostTransport = ChannelKrpcTransport(workerToHost, hostToWorker, coroutineContext)
        val workerTransport = ChannelKrpcTransport(hostToWorker, workerToHost, coroutineContext)
        val client = RunHostKrpcClient(hostTransport)
        val server = RunHostKrpcServer(workerTransport, logging.service, endpoint)
        val request = RunExecuteRequest(
            identity.runId,
            OperationCallerWire(
                "com.example.fixture", 1, "ANDROID", "ARM64", 31,
                "main", "ghostlock.consumer", "fixture-consumer",
            ),
            OperationRefWire("dev.ghostlock.fixture", "surface", "run"),
            OperationValueWire.StringValue("same-q"),
        )
        val invocations = AtomicInteger()
        val stops = AtomicInteger()
        val closes = AtomicInteger()
        val closeEntered = CountDownLatch(1)
        val releaseClose = CountDownLatch(1)
        try {
            val beforeAttach = runCatching {
                withTimeout(2_000L) { client.execution.execute(request, emptyFlow()).toList() }
            }.exceptionOrNull()
            assertTrue(beforeAttach != null)

            endpoint.attach(
                rpc = object : RunExecutionRpc {
                    override fun execute(
                        request: RunExecuteRequest,
                        hostCommands: Flow<RunHostCommand>,
                    ): Flow<WorkerEvent> {
                        invocations.incrementAndGet()
                        assertEquals("same-q", (request.request as OperationValueWire.StringValue).value)
                        return flowOf(WorkerEvent.Started(request.runId))
                    }
                },
                requestStop = { stops.incrementAndGet() },
                close = {
                    closes.incrementAndGet()
                    closeEntered.countDown()
                    check(releaseClose.await(5, TimeUnit.SECONDS))
                },
            )
            assertEquals(listOf(WorkerEvent.Started(identity.runId)), withTimeout(2_000L) {
                client.execution.execute(request, emptyFlow()).toList()
            })
            endpoint.requestStop()
            endpoint.requestStop()
            val closeThreads = List(2) { thread { endpoint.close() } }
            try {
                assertTrue(closeEntered.await(5, TimeUnit.SECONDS))
                assertEquals(1, closes.get())
            } finally {
                releaseClose.countDown()
                closeThreads.forEach(Thread::join)
            }
            assertEquals(1, invocations.get())
            assertEquals(1, stops.get())
            assertEquals(1, closes.get())
        } finally {
            releaseClose.countDown()
            client.close()
            server.close()
            hostTransport.close()
            workerTransport.close()
            logging.close()
        }
    }

    @Test
    fun androidExecutionMessagesKeepFrozenLocaleAndFailClosedWithoutResolver() {
        val prior = Locale.getDefault()
        val messages = frozenAndroidPluginMessages("en-CA")
        Locale.setDefault(Locale.JAPAN)
        try {
            assertEquals("en-CA", messages.locale.value)
            val failure = assertThrows(IllegalStateException::class.java) {
                messages.message("must-not-return-key", emptyMap<String, PluginValue>())
            }
            assertTrue(failure.message.orEmpty().contains("unsupported in H6 3B-2"))
        } finally {
            Locale.setDefault(prior)
        }
    }

    @Test
    fun rpcRecordReplaysOriginalIdentityIntoProductContext() = runBlocking {
        val events = Collections.synchronizedList(mutableListOf<LogEvent>())
        val sink = object : AbstractAppender("host-product", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) { events += event.toImmutable() }
        }
        val context = IsolatedLog4jContext.start("host-app-product", listOf(sink))
        replayRemoteLog(
            RunLoggingIdentity("host-stream", 1),
            LogRecord(
                loggerName = "plugin.same-name",
                level = "WARN",
                message = "host-event",
                sourceCategory = "KOTLIN",
                marker = null,
                context = mapOf(
                    "ghostlock.plugin.id" to "owner.plugin",
                    "ghostlock.module.id" to "native",
                ),
                throwable = null,
            ),
            context.logger("plugin.same-name"),
        )

        assertTrue(context.close(3, java.util.concurrent.TimeUnit.SECONDS))
        assertEquals(1, events.size)
        assertEquals("owner.plugin", events.single().contextMap["ghostlock.plugin.id"])
        assertEquals("native", events.single().contextMap["ghostlock.module.id"])
        assertEquals("host-stream", events.single().contextMap["ghostlock.run.id"])
    }
}
